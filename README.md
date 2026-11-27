## SISTEMA DE CADASTRO DE CLIENTES

Sistema CRUD de clientes feito a partir do curso da devmedia.com.br. A versão original era desktop (Swing); agora a aplicação **roda em HTTP**, com servidor embutido do JDK (`com.sun.net.httpserver`) e **sem dependências além do driver MySQL**.

Funcionalidades: login, cadastro, alteração, exclusão (individual e total), listagem e consulta com filtros (nome, CPF, sexo, ordenação), com validação de campos.

## Tecnologias

- Java SE 8+ (servidor HTTP do JDK, HTML gerado no servidor)
- MySQL + JDBC
- Padrões: DAO, DTO, BO, Front Controller

## Como executar

1. Crie o banco `curso_devmedia` com as tabelas `TB_UF`, `TB_ENDERECO`, `TB_PESSOA` e `TB_LOGIN` (ver `ARQUITETURA.md`, §5).
2. `cp src/config.properties.example src/config.properties` e preencha banco, usuário e senha. Opcional: `web.host` (padrão `127.0.0.1`) e `web.porta` (padrão `8080`).
3. Compile e execute (ajuste o caminho do MySQL Connector/J):

```bash
mkdir -p out
javac -encoding UTF-8 -d out $(find src -name '*.java')
java -cp out:src:conector.jar br.sistema.crud.jdbc.web.WebServer
```

4. Acesse **http://127.0.0.1:8080/**. Uma porta diferente pode ser passada como argumento.

### Senhas (`tb_login`)

As senhas são armazenadas com hash PBKDF2-HMAC-SHA256 + salt. Se a tabela ainda tem senhas em texto puro, faça backup e rode uma vez:

```bash
java -cp out:src:conector.jar br.sistema.crud.jdbc.MigrarSenhas
```

Isso amplia `tb_login.senha` para `VARCHAR(255)` e converte todas as linhas.

## Segurança

Sessão por cookie `HttpOnly`/`SameSite=Strict`, token CSRF em todos os POSTs, escape de HTML em toda saída, limite de tentativas de login, limite de corpo de requisição, cabeçalhos CSP/`nosniff`/`X-Frame-Options`, SQL com `PreparedStatement`, senhas com hash PBKDF2. O tráfego é **HTTP sem TLS**: por padrão o servidor escuta só em `127.0.0.1`; para expor na rede use um proxy reverso HTTPS.

## Documentação

Veja [`ARQUITETURA.md`](ARQUITETURA.md) para componentes, fluxos, modelo de dados e limitações.

## Imagens (versão Swing original)

![cadastro](https://cloud.githubusercontent.com/assets/16749983/24512743/cef3b59e-1545-11e7-8647-0d0120efb109.png)

![alterando dados](https://cloud.githubusercontent.com/assets/16749983/24513622/0e17ace2-1548-11e7-98c2-d09b975b2ed0.png)

![consulta](https://cloud.githubusercontent.com/assets/16749983/24513713/4fb66c38-1548-11e7-865d-7bfc3ff317ff.png)
