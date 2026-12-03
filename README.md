# Nexo — Rede Lúmen Diagnósticos

> Plataforma inteligente para registro, triagem e acompanhamento de chamados de suporte técnico em saúde e medicina diagnóstica.

Projeto desenvolvido no âmbito da **Residência Tecnológica Avanade 2026.2** (projeto originalmente denominado *AvanDesk-AI*), em parceria com o **Porto Digital**, a **CESAR School** e o programa **Embarque Digital**.

---

## 👥 Equipe — Squad 01

| Nome | Cargo / Papel |
|------|---------------|
| Luiz Henrique Souza | Tech Lead / Fullstack |
| Aguinaldo Anselmo da Costa Neto | Desenvolvedor Fullstack |
| Sarah Cyrne Ferreira | Líder — Product & Delivery Lead / UX-UI & Requisitos |
| Elis Maidi Tenório Chaprão | Backend & Banco de Dados |
| Marcos Antônio Taveira Fraga | QA, DevOps & Qualidade |
| Pedro Vinicius Silva de Souza | Frontend |

---

## 🏥 Contexto do Cliente: Rede Lúmen Diagnósticos

A **Rede Lúmen Diagnósticos** é uma rede fictícia de saúde e medicina diagnóstica (referência de mercado: *Dasa*) que realiza exames laboratoriais e de imagem:

* **Escala Operacional:** 14 unidades distribuídas em Pernambuco (sendo duas unidades operando 24 horas).
* **Público Atendido:** Pacientes particulares, convênios médicos, empresas e instituições hospitalares.
* **Corpo Colaborador:** Aproximadamente 900 profissionais (recepção, técnicos de laboratório, enfermagem, médicos, áreas administrativas e gestores).
* **Equipe de TI & Suporte:** Time enxuto de 7 analistas de suporte (com atendimento remoto e deslocamento presencial volante), responsável por sistemas corporativos, agendamento, recepção/autorização, impressoras de etiquetas de coleta, estações de trabalho e infraestrutura de rede.

---

## ⚠️ Desafios e Dores Operacionais

1. **Canais Fragmentados e Falta de Rastreabilidade:** Chamados chegam de forma caótica via grupos de WhatsApp, ligações, e-mails, conversas paralelas e planilhas isoladas, sem identificador único (`Código LUM-AAAA-NNNNNN`), gerando retrabalho e perda de histórico.
2. **"Tudo é Urgente" vs. Impacto Assistencial Real:** Gestores de unidade tendem a classificar qualquer ocorrência local como prioridade máxima. O suporte precisa de critérios objetivos para arbitrar a fila diferenciando um bloqueio na coleta/exame de paciente de um problema administrativo secundário.
3. **Falta de Visibilidade Operacional:** Dificuldade em identificar rapidamente quais analistas estão alocados em cada incidente, quais problemas dependem de fornecedores externos de sistemas e quais unidades possuem maior recorrência de falhas.
4. **Privacidade e LGPD na Saúde:** Nas solicitações de suporte, funcionários frequentemente anexam capturas de tela com nomes, CPFs ou dados médicos. O sistema de suporte **não deve armazenar resultados de exames nem prontuários clínicos**, registrando estritamente os dados técnicos necessários para a resolução.
5. **Estações Compartilhadas:** Múltiplos profissionais compartilham computadores nas recepções e laboratórios com ritmos de trabalho intensos, exigindo sessões seguras e formulários rápidos de preenchimento.

---

## 💡 Como o Nexo Transforma essa Realidade

O **Nexo** atua como o hub central inteligente de atendimento da Rede Lúmen Diagnósticos:

* 🏷️ **Identificador Único (`LUM-AAAA-NNNNNN`) e Centralização:** Cada chamado recebe um protocolo exclusivo, agrupando históricos de mensagens, anexos técnicos e status de resolução em um só lugar.
* 🤖 **Triagem Inteligente com IA:** Algoritmos analisam a descrição do ticket e apoiam o cálculo da prioridade com base na Matriz 3D (Severidade + Urgência + Impacto Operacional).
* 📝 **Entrada de Dados Guiada:** Sugere campos indispensáveis no momento da abertura (ex: identificação da unidade, setor, equipamento afetado e horário), reduzindo o vaivém de mensagens.
* ⏱️ **Gestão de Prazos e Fornecedores:** Acompanhamento transparente de incidentes encaminhados a parceiros externos com controle de protocolos e monitoramento de tempos de resposta.
* 🔒 **Segurança e Conformidade com LGPD:** Validação de anexos e orientações ativas para evitar a exposição indevida de dados clínicos de pacientes em tíquetes de suporte.

---

## 🛠️ Tecnologias & Arquitetura

| Camada | Tecnologia | Versão |
|--------|-----------|--------|
| **Frontend** | Angular + TypeScript + Tailwind CSS | Angular 22 · Tailwind CSS v4 |
| **Backend** | Java + Spring Boot (Maven) | Java 21 · Spring Boot 4.0.2 |
| **Banco de Dados** | PostgreSQL | 16+ |
| **Migrations** | Flyway | 11.x (`spring-boot-starter-flyway`) |
| **ORM** | Spring Data JPA / Hibernate | Gerenciado pelo Spring Boot BOM |
| **Auth** | JWT + Spring Security | Gerenciado pelo Spring Boot BOM |
| **Docs API** | SpringDoc OpenAPI / Swagger | 3.1.0 |
| **Containers** | Docker + Docker Compose | Ambiente local |
| **CI/CD** | GitHub Actions | — |
| **Deploy** | Vercel (front) · Render (back) · Supabase (DB) | Produção / Staging |

### Justificativa da Stack

| Aspecto | Decisão |
|---------|---------|
| **Frontend (Angular)** | Domínio prévio do dev frontend, sinergia com POO/TypeScript, formulários reativos nativos para abertura de chamados |
| **Backend (Java + Spring Boot)** | Base sólida da equipe em Java/OOP, ecossistema maduro e alinhado à Avanade, produtividade com Spring Data JPA e Bean Validation |
| **Banco (PostgreSQL)** | Familiaridade da equipe, integridade relacional ACID essencial para SLAs e auditoria de chamados |
| **Auth (JWT + Spring Security)** | Solução stateless, simples e direta para plataforma interna, sem overhead de auth social |
| **Testes** | JUnit 5 + Mockito (backend), Vitest (frontend) — abordagem didática e progressiva |
| **Deploy** | Custo zero para MVP — experiência prévia do Tech Lead com Vercel/Render |

---

## 📋 Pré-requisitos

Antes de começar, certifique-se de ter instalado:

| Ferramenta | Versão | Download |
|------------|--------|----------|
| **JDK** | 21 (Eclipse Temurin) | [adoptium.net](https://adoptium.net/) |
| **Node.js** | 22+ (LTS) | [nodejs.org](https://nodejs.org/) |
| **Docker Desktop** | 27+ | [docker.com](https://www.docker.com/products/docker-desktop/) |
| **Maven** | 3.9+ (ou usar `mvnw`) | incluso no projeto |
| **Angular CLI** | 22 | `npm install -g @angular/cli@22` |
| **Git** | 2.x+ | [git-scm.com](https://git-scm.com/) |

### Verificação rápida

```bash
java -version       # → openjdk 21.x.x
node -v             # → v22.x.x
npm -v              # → 10.x.x
docker --version    # → Docker 27.x.x
mvn -v              # → Maven 3.9.x (opcional se usar mvnw)
ng version          # → Angular CLI 21.x.x
git --version       # → git 2.x.x
```

---

## 🚀 Configuração do Ambiente & Comandos de Execução

### 1. Clonar o repositório e configurar variáveis

```bash
git clone https://github.com/LouisLuos/AvanDesk-AI.git
cd AvanDesk-AI

# Copiar o arquivo de variáveis de ambiente
cp .env.example .env
```

### 2. Subir o Banco de Dados (PostgreSQL via Docker)

```bash
# Subir o banco em background
docker compose up -d

# Verificar se está rodando e saudável
docker compose ps

# Conectar no banco via terminal (opcional, para debug)
docker exec -it avandesk-db psql -U avandesk -d avandesk_db

# Parar o banco (dados persistem no volume)
docker compose down

# Parar e APAGAR todos os dados (reset total)
docker compose down -v
```

### 3. Iniciar o Backend

```bash
cd backend

# Compilar o projeto
./mvnw clean compile

# Rodar os testes
./mvnw test

# Iniciar a aplicação (banco Docker precisa estar rodando!)
./mvnw spring-boot:run
# API disponível em http://localhost:8080
# Health check em http://localhost:8080/health
# Swagger UI em http://localhost:8080/swagger-ui
```

### 4. Iniciar o Frontend

```bash
cd frontend

# Instalar dependências
npm install

# Rodar o servidor de desenvolvimento
ng serve
# Aplicação disponível em http://localhost:4200

# Rodar os testes
ng test --watch=false
```

---

## 🎬 Modo Demo / Simulação Operacional (Perfil `demo`)

Para apresentar ou ilustrar o sistema com a massa simulada em escala real da **Rede Lúmen Diagnósticos** (**180 chamados em 60 dias · 14 unidades + Sede Administrativa · 7 analistas · 30 solicitantes · 5 fornecedores externos**), utilize o perfil `demo`. Veja o roteiro completo em [docs/guia-simulacao-demo.md](./docs/guia-simulacao-demo.md).

### Subir a demo rapidamente

**Opção A — Docker Compose completo (recomendado):**

```bash
# Na raiz do repositório (sobe Postgres, Mailpit, Backend em perfil demo e Frontend)
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --build
```

**Opção B — Execução manual (Postgres no Docker + Maven/Angular locais):**

```powershell
# 1. Subir Postgres
docker compose up -d postgres

# 2. Subir Backend com perfil demo (no PowerShell, mantenha as aspas em "-D...")
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"
# No Bash/Linux/macOS: ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo

# 3. Subir Frontend
cd ../frontend
npm start
```

- **Frontend:** `http://localhost:4200`
- **API Backend:** `http://localhost:8080` (Swagger UI: `http://localhost:8080/swagger-ui`)
- **Mailpit (caixa de e-mails local):** `http://localhost:8025`

> **Resetar a massa demo do zero:** `docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v` e suba novamente.

### 🔑 Credenciais da Demo (7 Analistas + Liderança + Gestor + Solicitante)

Todos os usuários de desenvolvimento e simulação utilizam a senha padrão **`nexo-dev-2026`** (login exclusivo por **e-mail e senha**):

| Perfil | Nome | E-mail | Escopo / Uso na Demonstração |
| :--- | :--- | :--- | :--- |
| **`LIDERANCA_TI`** | Liderança Dev | `lideranca@lumen.local` | Painel Administrativo (HU08/HU23), gestão de unidades, analistas e gestores |
| **`ANALISTA_SUPORTE`** | Analista Dev Um | `analista1@lumen.local` | Fila de chamados, triagem Matriz 3D, escalonamento e resolução *(base V6)* |
| **`ANALISTA_SUPORTE`** | Analista Dev Dois | `analista2@lumen.local` | Fila de chamados e atendimento *(seed dev)* |
| **`ANALISTA_SUPORTE`** | Camila Ferreira | `camila.ferreira@lumen.local` | Analista da equipe de 7 profissionais *(seeder `demo`, carga M02)* |
| **`ANALISTA_SUPORTE`** | Rafael Monteiro | `rafael.monteiro@lumen.local` | Analista da equipe de 7 profissionais *(seeder `demo`, carga M02)* |
| **`ANALISTA_SUPORTE`** | Lucas Barbosa | `lucas.barbosa@lumen.local` | Analista da equipe de 7 profissionais *(seeder `demo`, carga M02)* |
| **`ANALISTA_SUPORTE`** | Mariana Alencar | `mariana.alencar@lumen.local` | Analista da equipe de 7 profissionais *(seeder `demo`, carga M02)* |
| **`ANALISTA_SUPORTE`** | Thiago Santana | `thiago.santana@lumen.local` | Analista da equipe de 7 profissionais *(seeder `demo`, carga M02)* |
| **`GESTOR_UNIDADE`** | Gestor Boa Viagem | `gestor.bvg@lumen.local` | Painel filtrado exclusivamente para **U.03 Boa Viagem** (`LUM-BVG`) |
| **`SOLICITANTE`** | Ana Paula Ribeiro | `ana.ribeiro@lumen.local` | Portal do Solicitante (HU18): abertura, Meus Chamados e chat *(conta verificada)* |

### 🏥 Unidades da Rede Lúmen Diagnósticos (14 Unidades + Sede Administrativa)

As 5 unidades iniciais são criadas pela migration `V6` e as outras 9 são adicionadas automaticamente (de forma idempotente) pelo `SimulacaoOperacaoSeeder` no perfil `demo`:

| # | Código | Unidade | Localização | Atendimento 24h | Origem |
| :-: | :--- | :--- | :--- | :-: | :--- |
| 1 | `LUM-DRB` | **U.01 Derby** | Praça do Derby, 210 | ✅ Sim | Seeder `demo` |
| 2 | `LUM-GRC` | **U.02 Graças** | Av. Rui Barbosa, 890 | Não | Seeder `demo` |
| 3 | `LUM-BVG` | **U.03 Boa Viagem** | Rua Boa Viagem, 123 | Não | Base (`V6`) |
| 4 | `LUM-ESP` | **U.04 Espinheiro** | Rua da Hora, 420 | Não | Seeder `demo` |
| 5 | `LUM-OLI` | **U.05 Olinda** | Av. Getúlio Vargas, 1120 | Não | Seeder `demo` |
| 6 | `LUM-CFT` | **U.06 Casa Forte** | Av. Dezessete de Agosto, 650 | Não | Seeder `demo` |
| 7 | `LUM-RCT` | **U.07 Recife Centro** | Av. Agamenon Magalhães, 400 | ✅ Sim | Base (`V6`) |
| 8 | `LUM-PIN` | **U.08 Pina** | Av. Herculano Bandeira, 310 | ✅ Sim | Seeder `demo` |
| 9 | `LUM-MAD` | **U.09 Madalena** | Rua Real da Torre, 780 | Não | Seeder `demo` |
| 10 | `LUM-PAU` | **U.10 Paulista** | Av. Marechal Floriano, 145 | Não | Seeder `demo` |
| 11 | `LUM-BVT` | **U.11 Boa Vista** | Rua da Aurora, 50 | Não | Base (`V6`) |
| 12 | `LUM-CAB` | **U.12 Cabo de Santo Agostinho** | Av. Historiador Pereira, 505 | Não | Seeder `demo` |
| 13 | `LUM-CMG` | **U.13 Camaragibe** | Av. Bom Pastor, 330 | Não | Seeder `demo` |
| 14 | `LUM-JBT` | **U.14 Jaboatão** | Av. Barreto de Menezes, 200 | Não | Base (`V6`) |
| 15 | `LUM-SED` | **Sede Administrativa** | Rua do Bom Jesus, 10 | Não | Base (`V6`) |

> **Unidade inativa de teste (`R__dados_dev.sql`):** `U.20 Caruaru` (`LUM-CRU`, `ativo = false`) — mantida desativada no seed de dev para validar o bloqueio de abertura de novos chamados em unidades inativas.

---

## 🔐 Variáveis de Ambiente

Todas as variáveis estão documentadas no arquivo [`.env.example`](./.env.example). Copie-o para `.env` e ajuste conforme necessário:

| Variável | Descrição | Valor padrão (dev) |
|----------|-----------|-------------------|
| `POSTGRES_DB` | Nome do banco de dados | `avandesk_db` |
| `POSTGRES_USER` | Usuário do PostgreSQL | `avandesk` |
| `POSTGRES_PASSWORD` | Senha do PostgreSQL | `avandesk_dev` |
| `DATABASE_URL` | URL JDBC de conexão | `jdbc:postgresql://localhost:5433/avandesk_db` |
| `SPRING_PROFILES_ACTIVE` | Perfil ativo do Spring Boot | `dev` |
| `SERVER_PORT` | Porta da API backend | `8080` |
| `JWT_SECRET` | Chave secreta para assinatura JWT | *(definir em produção)* |
| `JWT_EXPIRATION` | Tempo de expiração do token (ms) | `86400000` (24h) |

> ⚠️ **LGPD & Segurança:** Nunca commitar o arquivo `.env` com credenciais reais. O `.gitignore` já exclui este arquivo.

---

## 📁 Estrutura do Repositório

```text
AvanDesk-AI/
├── .github/
│   ├── workflows/
│   │   └── ci.yml                          ← Pipeline CI/CD (GitHub Actions)
│   ├── convencoes-git-workflow-lumen.md    ← Convenções de Git Flow e Commits
│   └── pull_request_template.md           ← Template padrão de Pull Request
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/avandesk/api/
│   │   │   │   ├── core/                   ← Configs, exceções globais, ApiResponse, health e seeder demo
│   │   │   │   ├── usuario/                ← Autenticação JWT, analistas, gestores, solicitantes e recuperação de senha
│   │   │   │   ├── chamado/                ← Ciclo de vida de chamados, anexos, escalonamentos, mesclagem e histórico
│   │   │   │   ├── solicitante/            ← Portal do Solicitante (Meus Chamados, abertura e chat)
│   │   │   │   ├── dashboard/              ← Painel Administrativo, métricas SLA (M01–M12) e gráficos (HU08/HU23)
│   │   │   │   ├── sla/                    ← Domínio de cálculo de SLA e Matriz 3D
│   │   │   │   ├── notificacao/            ← Port/Adapter de notificações por e-mail
│   │   │   │   ├── unidade/                ← Gestão de unidades diagnósticas
│   │   │   │   ├── catalogo/               ← Categorias e sistemas/equipamentos
│   │   │   │   └── AvanDeskApiApplication.java
│   │   │   └── resources/
│   │   │       ├── db/migration/           ← Migrations versionadas (Flyway V1..V17)
│   │   │       ├── db/seed/                ← Seeds de desenvolvimento
│   │   │       ├── templates/email/        ← Templates HTML/TXT de notificação
│   │   │       ├── application.yml
│   │   │       ├── application-demo.yml
│   │   │       └── application-prod.yml
│   │   └── test/
│   ├── mvnw / mvnw.cmd
│   └── pom.xml
├── frontend/
│   ├── src/
│   │   ├── app/
│   │   │   ├── core/                      ← Serviços singleton, interceptors, guards
│   │   │   ├── shared/                    ← Componentes, pipes, diretivas reutilizáveis
│   │   │   ├── features/                  ← Módulos de feature (lazy-loaded)
│   │   │   ├── layouts/                   ← Layouts (main, auth)
│   │   │   └── models/                    ← Interfaces TypeScript e DTOs
│   │   ├── environments/
│   │   └── styles.css                     ← Tailwind CSS entry point
│   ├── .postcssrc.json
│   ├── proxy.conf.json
│   └── package.json
├── docs/
│   ├── adr/
│   │   ├── README.md
│   │   └── ADR-001-modularizacao-package-by-feature.md
│   ├── 01-analise-de-dominio-Nexo.md
│   ├── 02-requisitos-funcionais.md
│   ├── 03-requisitos-nao-funcionais.md
│   ├── 04-historias-de-usuario-Nexo.md
│   ├── 05-backlog-geral-mvp.md
│   ├── 06-documentacao-api-mvp.md
│   ├── guia-simulacao-demo.md
│   ├── openapi-mvp.yaml
│   ├── swagger-ui.html
│   ├── definicao-tecnica-ambiente.md
│   └── plano-setup-ambiente.md
├── .env.example
├── .gitignore
├── docker-compose.yml
├── docker-compose.demo.yml
└── README.md
```

---

## 📚 Documentação e Padrões de Engenharia

* 📑 [Convenções de Git Flow, Branches e Commits](./.github/convencoes-git-workflow-lumen.md)
* 📋 [Template Oficial de Pull Request](./.github/pull_request_template.md)
* 🏛️ [Architecture Decision Records (ADRs)](./docs/adr/README.md) — incl. [ADR-001: Modularização Package-by-Feature](./docs/adr/ADR-001-modularizacao-package-by-feature.md)
* 🎬 [Guia de Simulação Operacional e Demo (Perfil `demo`)](./docs/guia-simulacao-demo.md)
* 🛠️ [Plano de Setup do Ambiente](./docs/plano-setup-ambiente.md)
* ⚙️ [Definição Técnica & Ambiente](./docs/definicao-tecnica-ambiente.md)
* 📊 [Análise de Domínio](./docs/01-analise-de-dominio-Nexo.md)
* ⚙️ [Requisitos Funcionais](./docs/02-requisitos-funcionais.md)
* 🛡️ [Requisitos Não Funcionais](./docs/03-requisitos-nao-funcionais.md)
* 📖 [Histórias de Usuário do MVP](./docs/04-historias-de-usuario-Nexo.md)
* 📋 [Backlog Geral do MVP](./docs/05-backlog-geral-mvp.md)
* 🔌 [Documentação da API](./docs/06-documentacao-api-mvp.md) · [OpenAPI YAML](./docs/openapi-mvp.yaml)
