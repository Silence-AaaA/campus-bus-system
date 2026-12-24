# 校园班车订票管理系统

## 快速启动（Windows）

首次运行请先完成下方第 1～3 节的配置。日常启动时，确认 MySQL 正在运行，在项目根目录打开两个 PowerShell 窗口。

**窗口 A · 后端**

```powershell
cd backend
mvn "-Dspring-boot.run.profiles=local" spring-boot:run
```

**窗口 B · 前端**

```powershell
cd frontend
npm.cmd run dev
```

打开 http://localhost:5173 。若端口变化，以窗口 B 的 `Local` 地址为准。

## 项目说明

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

**首次配置**：在 `backend` 目录中复制 `application-local.example.yml`，将副本命名为 `application-local.yml`。已有此文件时直接编辑，不要覆盖。

- 必填：`DB_USERNAME`、`DB_PASSWORD` 填本机 MySQL 账号和密码，`JWT_SECRET` 填自行生成的随机密钥（至少 32 字节）。数据库默认连接 `localhost:3306/campus_bus`，地址不同时修改 `DB_URL`。
- 注册验证码：`MAIL_USERNAME` 填发件邮箱，`MAIL_PASSWORD` 填 SMTP 授权码。使用预置账号可留空。
- 外部模型：按服务商要求填写 `AI_BASE_URL`、`AI_MODEL`、`AI_API_KEY`，再将 `AI_ENABLED` 设为 `true`。默认使用本地规则。

**启动后端**：确认 MySQL 服务已启动，在项目根目录打开 Windows PowerShell，执行：

```powershell
cd backend
mvn "-Dspring-boot.run.profiles=local" spring-boot:run
```

Spring Boot 自动读取 `backend/application-local.yml`，无须在终端设置数据库账号和密码。修改配置后重启后端。提交或打包时只保留示例文件，排除 `application-local.yml`。

运行后端集成测试：

```powershell
$env:JAVA_HOME = "D:\APPS\JDK17"
& "D:\APPS\apache-maven-3.10.3\bin\mvn.cmd" test
```

## 3. 启动前端服务

在项目根目录另开 PowerShell 窗口。仅首次安装或依赖变化时需要执行 `npm.cmd ci`。

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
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

1. **管理员**登录（`admin` / `admin123`）→ 从「运营概览」进入「线路管理」，打开 `R004` 草稿线路「站点与地图」抽屉（高德地图点选坐标 / 断网手动输入）完成站点配置并启用；
2. 进入「班次管理」新增班次，展示自动生成 2+2 座位及「座位图」弹窗；
3. 切换**乘客**登录（`20240001` / `123456`）→ 在「班车查询」选择站点及发车日期，点击班次联动校园线路图和预计到站时间，也可在「出行助手」描述目的地和时间，切换备选或换乘分段，选座并确认订票；
4. 乘客在「我的行程」查看电子凭证、到站时刻，或发起退票申请；
5. 切回**管理员** → 在「订单与退票」点击「仅看待审退票」，审批通过后核验座位释放、余票回补；
6. 进入「运营统计」展示顶部汇总卡、按班次统计（含取消班次状态识别）及按线路汇总（防倍增预聚合）；
7. 回到「班次管理」演示有订单班次删除保护（409）与 0 订单班次（如 `苏A·C3002`）软删除后同时段重新排班。
