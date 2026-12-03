# AgriConnect Togo — commandes de développement. `make help` pour la liste.
SHELL := /bin/bash
.DEFAULT_GOAL := help

COMPOSE := docker compose --env-file .env -f infra/docker-compose.yml
MVNW := cd backend && ./mvnw -B

# JDK : JAVA_HOME est utilisé en priorité s'il est défini. Sinon, repli sur un JDK 25 trouvé
# à un emplacement courant (paquet Arch, puis archive Temurin dans ~/.local/share/jdks),
# et en dernier recours le java du PATH.
ifeq ($(strip $(JAVA_HOME)),)
JDK25 := $(firstword $(wildcard /usr/lib/jvm/java-25-openjdk) $(wildcard $(HOME)/.local/share/jdks/jdk-25*))
ifneq ($(JDK25),)
export JAVA_HOME := $(JDK25)
endif
endif

.PHONY: help env up down logs backend web admin mobile test test-backend test-js lint lint-backend lint-js format gen-api

help: ## Affiche cette aide
	@grep -E '^[a-zA-Z_-]+:.*?## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-14s\033[0m %s\n", $$1, $$2}'

env: ## Crée .env depuis .env.example s'il n'existe pas
	@test -f .env || (cp .env.example .env && echo ".env créé depuis .env.example")

up: env ## Démarre l'infrastructure (PostGIS, Redis, S3, Mailpit) et attend les healthchecks
	$(COMPOSE) up -d --wait
	$(COMPOSE) ps

down: ## Arrête l'infrastructure (les volumes sont conservés)
	$(COMPOSE) down

logs: ## Suit les journaux de l'infrastructure
	$(COMPOSE) logs -f --tail=100

backend: env ## Lance le backend en profil dev (http://localhost:8080, Swagger : /swagger-ui.html)
	set -a && source .env && set +a && $(MVNW) spring-boot:run -Dspring-boot.run.profiles=dev

web: env ## Lance l'application web (http://localhost:3000)
	set -a && source .env && set +a && pnpm --filter @agriconnect/web dev

admin: env ## Lance le back-office (http://localhost:3001)
	set -a && source .env && set +a && pnpm --filter @agriconnect/admin dev

mobile: env ## Lance Expo : scanner le QR code avec Expo Go (même Wi-Fi que cette machine)
	set -a && source .env && set +a && cd apps/mobile && pnpm start

test: test-backend test-js ## Lance tous les tests

test-backend: ## Tests backend (unitaires + intégration Testcontainers, Docker requis)
	$(MVNW) verify

test-js: ## Tests JS/TS
	pnpm test

lint: lint-backend lint-js ## Lint + typecheck + format de tout le dépôt

lint-backend: ## Vérifie le formatage Java (Spotless)
	$(MVNW) spotless:check

lint-js: ## ESLint, typecheck TypeScript et Prettier
	pnpm lint
	pnpm typecheck
	pnpm format:check

format: ## Formate le code (Spotless + Prettier)
	$(MVNW) spotless:apply
	pnpm format

gen-api: ## Exporte l'OpenAPI du backend et régénère packages/api-client
	$(MVNW) test -Dtest=OpenApiExportTest -Dsurefire.failIfNoSpecifiedTests=false
	pnpm gen:api
