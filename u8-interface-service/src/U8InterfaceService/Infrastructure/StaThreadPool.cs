using System;
using System.Collections.Concurrent;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;

namespace U8InterfaceService.Infrastructure
{
    /// <summary>
    /// STA 线程池：所有 U8 COM 调用必须经这里投递到专用 STA 线程执行。
    ///
    /// 为什么需要：U8 的 CO/UBAPI 组件是 VB6 写的，VB6 COM 对象是单线程套间（STA）——
    /// 对象只能在创建它的线程上调用，且该线程必须有消息泵。Web 服务器（OWIN/HttpListener）
    /// 的请求线程是 MTA，直接在请求线程里 new COM 对象会跨套间封送，轻则极慢，
    /// 重则挂死、串话（多请求共用组件内部状态）。商用网关的「STA 线程调度」就是这一层。
    ///
    /// 设计：固定 N 个 STA 线程（配置 U8.StaThreadCount，默认 4），BlockingCollection 队列分发；
    /// 每个工作项在 STA 线程上同步执行，结果经 TaskCompletionSource 回到请求线程；
    /// 异常隔离（单次调用抛错不杀线程）；超时只放弃等待——COM 调用本身无法强杀，
    /// 卡死的调用会占住一个 STA 线程，所以线程数要留余量，WatchDog 慢请求标记帮助定位。
    /// COM 对象必须在创建它的 STA 线程上释放（ComUtil.Release 在工作项 finally 里调用）。
    /// </summary>
    public sealed class StaThreadPool : IDisposable
    {
        private sealed class WorkItem
        {
            public Func<object> Work;
            public TaskCompletionSource<object> Completion;
            public string Name;
        }

        private readonly BlockingCollection<WorkItem> _queue = new BlockingCollection<WorkItem>();
        private readonly Thread[] _threads;
        private readonly int _defaultTimeoutSeconds;

        public StaThreadPool(int threadCount, int defaultTimeoutSeconds)
        {
            if (threadCount < 1) threadCount = 1;
            _defaultTimeoutSeconds = defaultTimeoutSeconds > 0 ? defaultTimeoutSeconds : 120;
            _threads = new Thread[threadCount];
            for (var i = 0; i < threadCount; i++)
            {
                var t = new Thread(RunLoop)
                {
                    Name = "U8-STA-" + (i + 1),
                    IsBackground = true,
                };
                t.SetApartmentState(ApartmentState.STA); // 必须在 Start 前设置
                t.Start();
                _threads[i] = t;
            }
            SimpleLog.Info(string.Format("STA 线程池启动：{0} 个线程，默认超时 {1}s", threadCount, _defaultTimeoutSeconds));
        }

        /// <summary>当前排队等待的工作项数（健康检查/WatchDog 可见）。</summary>
        public int QueueLength { get { return _queue.Count; } }
        public int ThreadCount { get { return _threads.Length; } }

        /// <summary>
        /// 把工作投递到 STA 线程执行并异步等待结果。work 内部创建的 COM 对象必须在 work 内释放。
        /// 超时抛 TimeoutException（调用可能仍在 STA 线程上跑，幂等键防重复生单兜底）。
        /// </summary>
        public async Task<T> ExecuteAsync<T>(string name, Func<T> work, int timeoutSeconds = 0)
        {
            var item = new WorkItem
            {
                Name = name,
                Work = delegate { return work(); },
                Completion = new TaskCompletionSource<object>(TaskCreationOptions.RunContinuationsAsynchronously),
            };
            _queue.Add(item);
            var timeout = timeoutSeconds > 0 ? timeoutSeconds : _defaultTimeoutSeconds;
            var finished = await Task.WhenAny(item.Completion.Task, Task.Delay(TimeSpan.FromSeconds(timeout)))
                .ConfigureAwait(false);
            if (finished != item.Completion.Task)
            {
                SimpleLog.Error(string.Format("STA 调用超时（{0}s） name={1} queue={2}：COM 调用无法强杀，线程可能被占用",
                    timeout, name, _queue.Count));
                throw new TimeoutException(string.Format(
                    "U8 COM 调用超时（{0}s，{1}）。单据可能已生成，Java 侧重试时幂等键会防重复；请查 WatchDog 与 U8 单据确认。",
                    timeout, name));
            }
            return (T)await item.Completion.Task.ConfigureAwait(false);
        }

        private void RunLoop()
        {
            foreach (var item in _queue.GetConsumingEnumerable())
            {
                try
                {
                    var result = item.Work();
                    item.Completion.TrySetResult(result);
                }
                catch (Exception ex)
                {
                    // 异常隔离：透传给调用方，线程继续服务下一个工作项
                    item.Completion.TrySetException(ex);
                }
            }
        }

        public void Dispose()
        {
            _queue.CompleteAdding();
            foreach (var t in _threads) t.Join(TimeSpan.FromSeconds(5));
            _queue.Dispose();
        }
    }

    /// <summary>COM 对象释放工具：必须在创建对象的 STA 线程上调用。</summary>
    public static class ComUtil
    {
        public static void Release(object comObject)
        {
            if (comObject == null) return;
            try
            {
                // 循环释放到引用计数归零；非 COM 对象（mock/普通对象）直接忽略
                while (Marshal.IsComObject(comObject) && Marshal.ReleaseComObject(comObject) > 0) { }
            }
            catch (Exception ex)
            {
                SimpleLog.Warn("COM 对象释放异常（忽略）：" + ex.Message);
            }
        }
    }
}
