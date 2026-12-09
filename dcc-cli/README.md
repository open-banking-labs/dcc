# dcc-cli

DCC 的 MCP 客户端。不新开命令 API，所有操作走 `/mcp` 的同一套工具契约。

```bash
go build -o dcc .
./dcc search 手机号 --kind DICTIONARY
./dcc describe ENTITY customer --version 1.0.0
./dcc generate customer 1.0.0 crm TABLE customer DDL
./dcc impact DICTIONARY phone.mobile DEPRECATE
./dcc call search '{"query":"客户","kinds":["CONCEPT"]}'
```

默认 endpoint `http://localhost:8080/mcp`，用 `--endpoint` 或 `DCC_MCP_ENDPOINT` 覆盖。

在首尔机上部署的实例跑在 `http://localhost:18081/mcp`：

```bash
./dcc --endpoint http://localhost:18081/mcp search --kind CONCEPT 客户
```
