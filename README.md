# Weir — Atomic Edge Rate Limiter (Redis + Lua)

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Stack](https://img.shields.io/badge/Stack-Java%20%7C%20Spring%20Boot%20%7C%20Redis%20%2B%20Lua%20%7C%20Vue%203-0f172a)

**Weir** é um **Rate Limiter atômico na borda** implementado com **Redis + scripts Lua (algoritmo Token Bucket)** e **Spring Boot**. Ele garante controle rigoroso de tráfego distribuído sem *race conditions*, distinguindo requisições aprovadas (`HTTP 200`) de excessos bloqueados (`HTTP 429 Too Many Requests`) em tempo real.

---

## Principais Funcionalidades

- **Execução Atômica no Redis (`EVALSHA` / Lua):** Leitura, recarga de tokens e débito em uma única operação atômica, eliminando condições de corrida sob alta concorrência.
- **Algoritmo Token Bucket:** Suporte a rajadas controladas (*burst*) com recarga contínua por janela de tempo.
- **Proteção FinOps & Anti-Abuse:** Ideal para proteger APIs públicas, gateways e endpoints de IA contra abuso e drenagem de recursos.
- **Painel Interativo (Vue 3 + TypeScript):** Simulador de rajadas com visualização imediata de `HTTP 200` vs `HTTP 429`, saldo de tokens e estado do bucket.

---

## Arquitetura

```text
Client / Burst Simulator (Vue 3)
       │
       ▼
Weir Edge Gateway (Spring Boot)
       │
       ▼
Redis + Atomic Lua Script (Token Bucket)
       ├── Tokens ≥ 1 ──► HTTP 200 OK (Allow)
       └── Tokens = 0 ──► HTTP 429 Too Many Requests (Throttle)
```

---

## Como Executar

```bash
git clone https://github.com/Vinis22/weir.git
cd weir
docker compose up --build
```

Após subir os containers, acesse o painel web na porta configurada no `docker-compose.yml`.

---

## Licença

Distribuído sob a licença **MIT**. Veja [LICENSE](LICENSE) para mais informações.
