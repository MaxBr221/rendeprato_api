# JWT stateless de curta duração com Refresh Token persistido e rotacionado via Bearer JSON

O `rendeprato-web` roda em origem separada (`http://localhost:5173`) e o produto prevê consumo futuro por clientes móveis, exigindo autenticação simples entre domínios sem depender de cookies cross-site nem acoplar cada requisição de API ao banco para validar sessão. Decidimos emitir Access Tokens JWT assinados com HMAC-SHA256 (15 minutos, stateless) acompanhados de Refresh Tokens opacos enviados no corpo JSON e armazenados no PostgreSQL apenas via hash SHA-256 com rotação a cada renovação e revogação explícita no logout.

## Considered Options

- **Refresh Token JWT puramente stateless:** evitaria a tabela `refresh_tokens`, mas impediria logout efetivo, rotação segura e bloqueio imediato em caso de comprometimento.
- **Refresh Token em cookie `HttpOnly`:** exigiria `allowCredentials` no CORS e proteção adicional contra CSRF entre origens separadas e dificultaria clientes móveis nativos.

## Consequences

- Endpoints públicos (`POST /api/v1/auth/**`, `POST /api/v1/planner/simulate`, `GET /api/v1/foods/**`, `GET /api/v1/taco/**`, OpenAPI e healthcheck) permanecem acessíveis sem autenticação; rotas autenticadas validam o JWT localmente sem consulta ao banco.
- A reutilização de um Refresh Token já revogado dispara a revogação de todos os refresh tokens ativos daquele **Usuário**, forçando novo login.
