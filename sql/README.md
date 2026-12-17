# MySQL 初始化说明

## 1. 账号与库

| 项 | 值 |
|----|-----|
| Host | localhost:3306 |
| 用户 | root |
| 密码 | 123456 |
| 库名 | office_agent |

## 2. 一键建库建表

在 MySQL 客户端执行：

```bash
mysql -uroot -p123456 < sql/mysql-schema.sql
```

或用 Navicat / Workbench 打开并执行 `sql/mysql-schema.sql`。

脚本会：

1. `CREATE DATABASE office_agent`
2. 创建全部业务表（dept / employee / product / sales_order / calendar_event /
   审计表 / office_task / approval_request / generated_report）

> 若你是旧库升级：重启应用即可，`DatabaseBootstrap` 会按 `schema.sql` 补建三张实战表。

## 3. 启动应用

```powershell
$env:AI_DASHSCOPE_API_KEY="你的Key"
cd office-agent
mvn spring-boot:run
```

应用会自动：

- 执行 `classpath:schema.sql`（IF NOT EXISTS，可重复）
- 执行 `classpath:data-org.sql` 写入组织主数据
- `SalesDataSeeder` 生成约 720 条销售订单

## 4. 若连接失败

1. 确认 MySQL 已启动  
2. 确认 root 密码是 `123456`（否则改 `application.properties`）  
3. 至少先建空库：`CREATE DATABASE office_agent DEFAULT CHARSET utf8mb4;`
