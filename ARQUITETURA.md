# Documentação de Arquitetura – Sistema de Cadastro de Clientes

> Onde algo é **inferido** (ex.: esquema do banco), isso é indicado explicitamente.

## 1. Visão geral

Aplicação **web Java SE** (HTTP, renderização HTML no servidor) que implementa um CRUD de pessoas/clientes sobre **MySQL**, acessado via **JDBC puro** (sem ORM, sem framework, sem Maven/Gradle). Originalmente era uma aplicação desktop Swing (curso DevMedia); a camada de apresentação foi substituída por um servidor HTTP embutido no JDK (`com.sun.net.httpserver`), **sem nenhuma dependência nova**. As camadas BO/DAO/DTO foram reaproveitadas.

| Item | Valor |
|---|---|
| Linguagem / plataforma | Java SE 8+ (servidor HTTP do próprio JDK) |
| Banco de dados | MySQL (`jdbc:mysql://localhost:3306/curso_devmedia`) |
| Driver | `com.mysql.jdbc.Driver` (Connector/J, não incluído no repo) |
| Build | Nenhum arquivo de build; compilar com `javac` (ver §8). `.jar` é ignorado pelo `.gitignore` |
| Pacote raiz | `br.sistema.crud.jdbc` |
| Ponto de entrada | `br.sistema.crud.jdbc.web.WebServer` (padrão `http://127.0.0.1:8080/`) |
| Protocolo | HTTP/1.1 sem TLS (ver §9) |

## 2. Estrutura do repositório

```
.
├── README.md
├── ARQUITETURA.md
├── imagens/                  # Capturas de tela da versão Swing original
└── src/
    ├── config.properties.example  # Modelo de configuração (copiar para config.properties)
    ├── config.properties          # Banco + (opcional) web.host/web.porta (NÃO versionado)
    └── br/sistema/crud/jdbc/
        ├── ConexaoUtil.java          # Singleton de conexão JDBC
        ├── web/                      # Camada de apresentação (HTTP/HTML)
        │   ├── WebServer.java        # main, configuração e ciclo de vida do servidor
        │   ├── AppHandler.java       # roteamento, segurança e controladores
        │   ├── Sessoes.java          # sessões em memória, CSRF, flash message
        │   └── Html.java             # geração de HTML/CSS e escape
        ├── MigrarSenhas.java         # Utilitário único: converte tb_login.senha para hash
        ├── util/
        │   └── SenhaUtil.java        # PBKDF2-HMAC-SHA256 + salt (gerar/verificar hash)
        ├── bo/                       # Regras de negócio / validações
        │   ├── LoginBO.java
        │   ├── PessoaBO.java
        │   └── UfBO.java
        ├── dao/                      # Acesso a dados (JDBC)
        │   ├── GenericoDAO.java
        │   ├── PessoaDAO.java
        │   ├── LoginDAO.java
        │   └── UfDAO.java
        ├── dto/                      # Objetos de transferência
        │   ├── PessoaDTO.java
        │   ├── EnderecoDTO.java
        │   ├── UfDTO.java
        │   └── LoginDTO.java
        └── exception/
            ├── NegocioException.java
            ├── PersistenciaExcpetion.java   (sic)
            └── ValidacaoException.java
```

## 3. Arquitetura em camadas

```mermaid
flowchart TD
    BROWSER[Navegador]
    subgraph WEB["Camada web (web)"]
        WS[WebServer<br/>HttpServer + pool 16 threads]
        AH[AppHandler<br/>rotas, CSRF, rate-limit, cabeçalhos]
        SS[Sessoes<br/>cookie SID, token CSRF, flash]
        HT[Html<br/>templates + esc]
    end
    subgraph BO["Camada de negócio (bo)"]
        LBO[LoginBO]
        PBO[PessoaBO]
        UBO[UfBO]
    end
    subgraph DAO["Camada de persistência (dao)"]
        GDAO["GenericoDAO&lt;T&gt;"]
        PDAO[PessoaDAO]
        LDAO[LoginDAO]
        UDAO[UfDAO]
    end
    DTO[(dto: Pessoa, Endereco, Uf, Login)]
    CU[ConexaoUtil<br/>Singleton]
    CFG[(config.properties)]
    DB[(MySQL)]

    BROWSER -- HTTP --> WS --> AH
    AH --> SS
    AH --> HT
    AH --> LBO --> LDAO
    AH --> PBO --> PDAO
    AH --> UBO --> UDAO
    PDAO -.implements.-> GDAO
    LDAO & PDAO & UDAO --> CU
    CU --> CFG
    CU --> DB
    PBO & PDAO & AH -.usam.-> DTO
```

Fluxo de dependência: **Navegador → web → BO → DAO → ConexaoUtil → MySQL**, com os DTOs atravessando as camadas. Toda a lógica de validação fica no BO; a camada web só converte parâmetros HTTP em DTOs e o resultado em HTML.

## 4. Componentes

### 4.1 Infraestrutura

#### `ConexaoUtil`
- **Singleton** (`getInstance()` sincronizado). O construtor lê `ResourceBundle.getBundle("config")` do classpath.
- `getConnection()` faz `Class.forName(driver)` e `DriverManager.getConnection(...)`: **abre uma nova conexão a cada chamada** (sem pool); os DAOs a fecham com try-with-resources.

#### `config.properties`
Chaves do banco: `br.edu.devmedia.drive.mysql`, `br.edu.devmedia.url.conexao`, `br.edu.devmedia.bd.usuario`, `br.edu.devmedia.bd.senha`. Chaves web opcionais: `web.host` (padrão `127.0.0.1`) e `web.porta` (padrão `8080`). O arquivo real está no `.gitignore`; o modelo é [`src/config.properties.example`](src/config.properties.example).

### 4.2 Camada web (`web`)

#### `WebServer` ([`WebServer.java`](src/br/sistema/crud/jdbc/web/WebServer.java))
- `main(String[] args)`: lê host/porta de `config.properties`; `args[0]` sobrescreve a porta. Cria `HttpServer`, registra o `AppHandler` no contexto `/`, usa pool fixo de 16 threads.
- Escuta por padrão apenas em **loopback**. Se o host configurado não for loopback, imprime aviso de que o tráfego é HTTP sem criptografia.

#### `AppHandler` ([`AppHandler.java`](src/br/sistema/crud/jdbc/web/AppHandler.java))
Roteador e controlador único (`HttpHandler`).

| Método | Rota | Ação |
|---|---|---|
| GET | `/login` | Formulário de login (campos `login`, `senha`, `_csrf`) |
| POST | `/login` | `LoginBO.logar`; sucesso → renova a sessão e redireciona a `/pessoas` |
| POST | `/logout` | Encerra a sessão |
| GET | `/pessoas` | Listagem com botões Editar/Excluir por linha |
| GET/POST | `/pessoas/nova` | Formulário de cadastro / grava (`PessoaBO.cadastrar`) |
| GET/POST | `/pessoas/{id}/editar` | Formulário preenchido (`buscaPorId`) / grava (`atualizar`) |
| GET/POST | `/pessoas/{id}/excluir` | Página de confirmação / executa `removePessoa` |
| POST | `/pessoas/excluir-todas` | `removeTudo` |
| GET | `/consulta` | Filtros `nome`, `cpf`, `sexo`, `ordem` → `listaConsulta` |
| GET | `/estilo.css` | CSS (público) |

Regras transversais implementadas no handler:
- **Autenticação**: todas as rotas exigem sessão válida, exceto `/login` e `/estilo.css`; sem sessão → `303` para `/login`.
- **CSRF**: todo `POST` exige o campo `_csrf` igual ao token da sessão; senão `403`.
- **Rate-limit de login**: 5 falhas em 5 minutos por IP → `429`.
- **Limite de corpo**: 64 KB (`413` acima disso).
- **Cabeçalhos**: `Content-Security-Policy` (`default-src 'none'; style-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'`), `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`; `Content-Type: text/html; charset=utf-8`.
- **Erros**: validação → `422`/`400` com a mensagem do BO; erros de banco são só registrados em log e o usuário vê mensagem genérica; id inexistente/inválido → `404`.
- **Integridade**: a UF enviada é conferida contra `UfBO.listaUfs()`; na edição, o id do endereço vem do banco, não do formulário. Padrão POST→Redirect→GET com mensagem *flash*.

#### `Sessoes` ([`Sessoes.java`](src/br/sistema/crud/jdbc/web/Sessoes.java))
Sessões em memória (perdem-se ao reiniciar). Cookie `SID` aleatório (`HttpOnly; SameSite=Strict; Path=/`), TTL de 30 minutos, token CSRF por sessão, mensagem *flash*, `renovar` após login (evita *session fixation*) e `encerrar`.

#### `Html` ([`Html.java`](src/br/sistema/crud/jdbc/web/Html.java))
Gera todas as páginas (`login`, `pagina`, `confirmacao`, `tabela`, `formPessoa`, `filtroConsulta`) e o CSS. **Todo dado dinâmico passa por `esc()`** (escape de `& < > " '`), prevenindo XSS armazenado.

### 4.3 Camada de negócio (`bo`)

| Classe | Responsabilidade |
|---|---|
| `LoginBO` | Exige login e senha preenchidos e delega a `LoginDAO.logar`; converte falhas em `NegocioException`. |
| `PessoaBO` | `cadastrar`, `atualizar`, `listagem(List<Integer>)` → `String[][10]`, `listaConsulta(nome, cpf, sexo\|null, orderBy)` → `String[][6]`, `buscaPorId`, `removePessoa`, `removeTudo`; validações `validaNome` (obrigatório, ≤ 30), `validaCpf` (11 dígitos numéricos), `validaDtNasc` (`dd/MM/yyyy`, não permissivo) e `validaEndereco` (todos os campos + UF), lançando `ValidacaoException`. |
| `UfBO` | `listaUfs()` → `UfDAO.listaEstado()`. |

### 4.4 Camada de persistência (`dao`)

- **`GenericoDAO<T>`**: interface `inserir`, `atualizar`, `deletar`, `listarTodos`, `buscarPorId` (lançam `PersistenciaExcpetion`).
- **`PessoaDAO`**: inserção, atualização, exclusão e `deletarTudo` em **transações** (`commit`/`rollback`); pessoa+endereço sempre juntos. Consultas com `LEFT JOIN TB_ENDERECO` e UFs resolvidas em memória (sem N+1). `PreparedStatement` em todos os valores; `orderBy` validado por *whitelist* (`nome`/`cpf`).
- **`LoginDAO`**: `SELECT id, senha FROM tb_login WHERE nome = ?` e verificação do hash em Java com `SenhaUtil.verificar`. Senhas legadas em texto puro ainda são aceitas (comparação em tempo constante) e, se o login der certo, são regravadas como hash (se a coluna for pequena demais o login continua funcionando e um aviso é logado).
- **`SenhaUtil`** (`util`): PBKDF2-HMAC-SHA256, 120.000 iterações, salt aleatório de 16 bytes; formato gravado `pbkdf2$iteracoes$salt$hash` (≈ 83 caracteres, em Base64). Verificação com `MessageDigest.isEqual`.
- **`MigrarSenhas`**: executa `ALTER TABLE tb_login MODIFY senha VARCHAR(255) NOT NULL` e converte, em uma transação, todas as senhas em texto puro para hash. Idempotente.
- **`UfDAO`**: `SELECT * FROM tb_uf ORDER BY id_uf`.

### 4.5 DTOs e exceções

```mermaid
classDiagram
    class PessoaDTO { Integer idPessoa; String nome; Long cpf; Character sexo; Date dtNascimento; EnderecoDTO enderecoDTO }
    class EnderecoDTO { Integer idEndereco; String logadouro; String bairro; String cidade; Long numero; Integer cep; UfDTO ufDTO }
    class UfDTO { Integer idUF; String siglaUF; String descrcao }
    class LoginDTO { Integer id; String nome; String senha }
    PessoaDTO --> "1" EnderecoDTO
    EnderecoDTO --> "1" UfDTO
```

Erros de grafia herdados fazem parte da API (`getLogadouro()`, `descrcao`, `PersistenciaExcpetion`). Exceções (todas *checked*): `PersistenciaExcpetion` (DAO), `NegocioException` (BO), `ValidacaoException` (validação de campos).

## 5. Modelo de dados (inferido; **não há DDL no repositório**)

```mermaid
erDiagram
    TB_UF ||--o{ TB_ENDERECO : "COD_UF"
    TB_ENDERECO ||--o{ TB_PESSOA : "COD_ENDERECO"
    TB_UF { int ID_UF PK
            string SIGLA
            string DESCRICAO }
    TB_ENDERECO { int ID_ENDERECO PK
                  string LOGADOURO
                  string BAIRRO
                  string CIDADE
                  bigint NUMERO
                  int CEP
                  int COD_UF FK }
    TB_PESSOA { int ID_PESSOA PK
                string NOME
                bigint CPF
                char SEXO
                date DT_NASC
                int COD_ENDERECO FK }
    TB_LOGIN { int id
               string nome
               string senha }
```

## 6. Fluxos principais

### 6.1 Login
```mermaid
sequenceDiagram
    actor U as Navegador
    participant AH as AppHandler
    participant SS as Sessoes
    participant LBO as LoginBO
    participant DB as MySQL
    U->>AH: GET /login
    AH->>SS: cria sessão (SID + CSRF)
    AH-->>U: HTML + Set-Cookie SID
    U->>AH: POST /login (login, senha, _csrf)
    AH->>AH: valida CSRF e rate-limit por IP
    AH->>LBO: logar(LoginDTO)
    LBO->>DB: SELECT ... WHERE nome=? AND senha=?
    alt válido
        AH->>SS: renovar(sessão)
        AH-->>U: 303 /pessoas (novo SID)
    else inválido
        AH-->>U: 401 + formulário
    end
```

### 6.2 Cadastro / edição
`GET /pessoas/nova` → formulário com UFs (`UfBO.listaUfs`) e token CSRF → `POST` → CSRF → conversão para DTOs → `PessoaBO.valida*` → `cadastrar`/`atualizar` (transação endereço+pessoa) → `303 /pessoas` com mensagem *flash*. Em caso de validação inválida a página é reexibida (`422`) com os valores digitados (escapados).

### 6.3 Exclusão
`GET /pessoas/{id}/excluir` mostra "Deseja realmente remover *nome*?" → `POST` com CSRF → `removePessoa(id)` → redireciona. `excluir-todas` segue o mesmo padrão (POST + CSRF).

### 6.4 Consulta
`GET /consulta?nome=&cpf=&sexo=&ordem=` → `PessoaBO.listaConsulta` → `PessoaDAO.filtraPessoa` (`LIKE` parametrizado, `ORDER BY` por whitelist). CPF não numérico → `400`.

## 7. Padrões de projeto

| Padrão | Onde |
|---|---|
| **DAO / DTO / BO** | `dao/*`, `dto/*`, `bo/*` |
| **Singleton** | `ConexaoUtil` |
| **Front Controller** | `AppHandler` (único ponto de entrada HTTP) |
| **Post/Redirect/Get + Flash** | `AppHandler` + `Sessoes` |
| **Exceções por camada** | `exception/*` |

## 8. Como executar

1. Criar o banco `curso_devmedia` com `TB_UF`, `TB_ENDERECO`, `TB_PESSOA`, `TB_LOGIN` (DDL não incluído – ver §5) e popular `TB_UF` e `TB_LOGIN`.
2. `cp src/config.properties.example src/config.properties` e preencher URL/usuário/senha (opcionalmente `web.host`/`web.porta`).
3. Compilar e executar (com o MySQL Connector/J em `conector.jar`):
   ```bash
   mkdir -p out
   javac -encoding UTF-8 -d out $(find src -name '*.java')
   java -cp out:src:conector.jar br.sistema.crud.jdbc.web.WebServer        # porta 8080
   java -cp out:src:conector.jar br.sistema.crud.jdbc.web.WebServer 9090   # outra porta
   ```
   (No Windows use `;` no lugar de `:` e listagem de arquivos equivalente.)
4. **Se `TB_LOGIN` já tem senhas em texto puro**, faça backup da tabela e rode uma vez `java -cp out:src:conector.jar br.sistema.crud.jdbc.MigrarSenhas`. Para criar novos usuários, grave `SenhaUtil.gerarHash(senha)` na coluna `senha` (VARCHAR(255)).
5. Abrir `http://127.0.0.1:8080/`.

## 9. Segurança e limitações conhecidas

| Tema | Situação |
|---|---|
| Transporte | **HTTP sem TLS.** Mantido em loopback por padrão. Para expor na rede, colocar atrás de um proxy reverso HTTPS (nginx, Caddy…); só então marcar o cookie como `Secure`. |
| Senhas de `TB_LOGIN` | **Com hash** (PBKDF2 + salt). Linhas legadas em texto puro são convertidas por `MigrarSenhas` ou no primeiro login bem-sucedido. Não há tela de cadastro/troca de senha; novos usuários exigem gerar o hash com `SenhaUtil`. |
| Senha do MySQL no histórico | O histórico local foi reescrito para remover `src/config.properties`; o remoto precisa de *force-push* e a senha antiga **deve ser rotacionada**. |
| Sessões | Em memória, uma instância apenas; reiniciar o servidor desloga todos. |
| Rate-limit | Por IP, em memória; atrás de proxy o IP visto será o do proxy. |
| Conexões | Sem pool (uma conexão por operação). |
| Testes automatizados / build | Inexistentes. |
| Autorização | Um único papel: qualquer usuário autenticado pode tudo. |

Correções já aplicadas ao código herdado: `ORDER BY` por whitelist, transações com `commit`/`rollback`, `LEFT JOIN` sem N+1, validações de login/data/endereço, colunas UF/CEP corretas, remoção de código morto, conversão dos arquivos para UTF-8 (compilar com `-encoding UTF-8`) e remoção da senha do repositório (`config.properties.example`).

## 10. Evolução sugerida
1. Maven/Gradle (`mysql-connector-j`) e script `schema.sql`.
2. HTTPS via proxy e cookie `Secure`; tela de cadastro/troca de senha de usuários.
3. Pool de conexões (HikariCP) e sessões persistentes se houver mais de uma instância.
4. Testes automatizados para `PessoaBO` (validações), `PessoaDAO.filtraPessoa` e `AppHandler`.
5. Filtros por UF/CEP na consulta (existiam no layout Swing, nunca foram usados).
