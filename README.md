# 校园班车订票管理系统

基于 **Spring Boot 3.5 + MyBatis 3.0.5 + MySQL 8.0.16+ + Vue 3 + Vite + Element Plus + Leaflet（高德瓦片 / GCJ-02）** 实现的前后端分离校园班车订票与运营管理系统，严格对齐 [系统分析.md](./系统分析.md)（7 张表、7 个 `ON DELETE RESTRICT` 外键、2 类角色、8 个核心视图、全量 CRUD 及 3 类必考原生 SQL）。

## 目录结构

```text
d:\demo\
├── 系统分析.md
├── README.md
├── sql/
│   ├── schema.sql          # 7 表建表、外键、CHECK 约束、生成列与索引
│   └── seed.sql            # BCrypt 密文账号、GCJ-02 站点坐标、动态日期班次与订单
├── backend/                # Spring Boot + MyBatis XML 原生 SQL 后端
└── frontend/               # Vue 3 + Vite + Element Plus + Leaflet 前端（纯平无渐变）
```

## 环境要求

- **JDK**：17（本机已安装于 `D:\APPS\JDK17`）
- **Maven**：3.9+（本机：`D:\APPS\apache-maven-3.10.3`）
- **MySQL**：8.0.16+（支持 `CHECK` 约束、生成列与递归 CTE）
- **Node.js**：20+ / npm 10+

## 1. 数据库初始化

使用 MySQL 客户端以 `utf8mb4` 字符集依次导入（推荐 `SOURCE` 方式避免 Windows 管道编码问题）：

```powershell
$env:MYSQL_PWD = "你的MySQL密码"
& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" --default-character-set=utf8mb4 -u root -e "SOURCE d:/demo/sql/schema.sql; SOURCE d:/demo/sql/seed.sql;"
```

## 2. 启动后端服务

默认配置：`DB_URL=jdbc:mysql://localhost:3306/campus_bus?...`、`DB_USERNAME=root`、`DB_PASSWORD=123456`、`SERVER_PORT=8080`。可通过环境变量覆盖：

```powershell
cd d:\demo\backend
$env:JAVA_HOME = "D:\APPS\JDK17"
$env:DB_PASSWORD = "123456"
$env:JWT_SECRET = "请替换为至少32字节的自定义密钥"
# QQ 邮箱注册验证码发信配置（需在 QQ 邮箱设置中开启 POP3/SMTP 服务并获取 16 位授权码）
$env:MAIL_HOST = "smtp.qq.com"
$env:MAIL_PORT = "465"
$env:MAIL_USERNAME = "你的QQ邮箱@qq.com"
$env:MAIL_PASSWORD = "你的16位SMTP授权码"
# 可选，默认与 MAIL_USERNAME 一致
# $env:MAIL_FROM = "你的QQ邮箱@qq.com"
& "D:\APPS\apache-maven-3.10.3\bin\mvn.cmd" spring-boot:run
```

运行后端集成测试：

```powershell
$env:JAVA_HOME = "D:\APPS\JDK17"
& "D:\APPS\apache-maven-3.10.3\bin\mvn.cmd" test
```

## 3. 启动前端服务

```powershell
cd d:\demo\frontend
npm install
npm run dev
```

访问 `http://localhost:5173`（Vite 已配置 `/api` 代理至 `http://localhost:8080`）。

## 预置测试账号

| 角色 | 账号 | 密码 | 姓名 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| 管理员 | `admin` | `admin123` | 张明远 | 预置管理员 |
| 管理员 | `dispatch01` | `admin123` | 李静 | 预置管理员 |
| 乘客（学生） | `20240001` | `123456` | 陈思远 | 含正常订票与已取消班次订单 |
| 乘客（学生） | `20240002` | `123456` | 林若溪 | 含待审退票与 0 元免费班次订单 |
| 乘客（学生） | `20240003` | `123456` | 周子航 | 含已退票订单（可重订） |
| 乘客（教职工） | `T10001` | `123456` | 王建国 | 含已驳回终态订单 |

## 5–8 分钟演示主线

1. **管理员**登录（`admin` / `admin123`）→ 进入「线路管理」，打开 `R004` 草稿线路「站点与地图」抽屉（高德地图点选坐标 / 断网手动输入）完成站点配置并启用；
2. 进入「班次管理」新增班次，展示自动生成 2+2 座位及「座位图」弹窗；
3. 切换**乘客**登录（`20240001` / `123456`）→ 在「班次与选座大厅」按线路+日期筛选，查看「路线图」（含预计到站时间轴与跨午夜班次 `23:40` 演示），选座订票并打开「电子凭证」（同时可展示已取消班次订单的红色警示与退票放行）；
4. 乘客在「我的订票与凭证」发起退票申请；
5. 切回**管理员** → 在「订单与退票管理」点击「仅看退票待审」，审批通过后核验座位变绿、余票回补；
6. 进入「运营统计」展示顶部汇总卡、按班次统计（含取消班次状态识别）及按线路汇总（防倍增预聚合）；
7. 回到「班次管理」演示有订单班次删除保护（409）与 0 订单班次（如 `苏A·C3002`）软删除后同时段重新排班。
