# container names in docker-compose.yml are built from this
export COMPOSE_PROJECT_NAME := "astro-dev-env"

default:
    @just --list


# --- env ---

# export secrets from infisical into .env
generate-env env="dev":
    infisical export --env={{env}} > .env


# --- services ---

# run a service (bot, api-central, support-bot, entitlements-expiration-job)
run service env="dev":
    infisical run --env={{env}} -- ./gradlew --console=plain :services:{{service}}:bootRun

run-bot env="dev": (run "bot" env)

run-api-central env="dev": (run "api-central" env)

run-support-bot env="dev": (run "support-bot" env)

run-entitlements-expiration-job env="dev": (run "entitlements-expiration-job" env)


# --- mcp server ---

# export the api-central OpenAPI spec and regenerate the MCP tools from it (needs mongo and redis running)
mcp-generate:
    ./gradlew --console=plain :services:api-central:generateOpenApiDocs
    cd services/mcp-server && npm run generate

# package the ChatGPT plugin (openai/ plus the shared skills) as services/mcp-server/build/astro-openai.zip for the OpenAI dashboard
mcp-openai-zip:
    cd services/mcp-server && rm -rf build/openai build/astro-openai.zip && mkdir -p build/openai \
        && cp -R openai/. build/openai/ && cp -R plugin/skills build/openai/skills \
        && cd build/openai && zip -qr ../astro-openai.zip . && echo "services/mcp-server/build/astro-openai.zip"


# --- docker compose (mongo, redis + ui tools) ---

docker-up *services:
    docker compose up -d {{services}}

docker-down:
    docker compose down

docker-logs *services:
    docker compose logs -f {{services}}


# --- quality ---

test service="":
    ./gradlew --console=plain {{ if service == "" { "test" } else { ":services:" + service + ":test" } }}

format:
    ./gradlew --console=plain ktlintFormat

lint:
    ./gradlew --console=plain detekt

hooks:
    prek run --all-files

deps:
    ./gradlew --console=plain dependencyUpdates
