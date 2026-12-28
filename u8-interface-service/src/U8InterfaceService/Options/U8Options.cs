namespace U8InterfaceService.Options;

/// <summary>U8 接口服务配置（appsettings.json 的 U8 节 / 环境变量 U8__*）。真实密钥只放服务器本地或环境变量。</summary>
public sealed class U8Options
{
    /// <summary>true=模拟模式：读返回演示数据、写返回 MOCK- 前缀模拟单号并在信封标注 code=MOCK。联调前自测用，生产必须 false。</summary>
    public bool MockMode { get; set; } = true;
    /// <summary>与 Java 侧 MES_U8_API_KEY 相同的值，请求头 X-Api-Key 校验。</summary>
    public string ApiKey { get; set; } = "";
    /// <summary>账套标识（与 Java 侧 MES_U8_ACCOUNT_SET / 接口配置页账套一致，仅作核对，不一致时拒绝）。</summary>
    public string AccountSet { get; set; } = "";
    /// <summary>U8 操作员账号：CO 写单以此身份登录 U8，单据制单人即此人，权限范围决定能写什么。</summary>
    public string OperatorAccount { get; set; } = "";
    public string OperatorPassword { get; set; } = "";
    /// <summary>账套库只读连接串（专用只读账号，只授 SELECT；写单绝不走 SQL）。</summary>
    public string ReadOnlyConnectionString { get; set; } = "";
    /// <summary>各单据 CO/UBAPI 组件 ProgID 占位，联调时按 U8 版本核实填写。</summary>
    public Dictionary<string, string> CoProgIds { get; set; } = new();
    /// <summary>接口生单后是否自动审核（须与工厂单据审核策略一致，默认人工审核）。</summary>
    public bool AutoAudit { get; set; } = false;
}
