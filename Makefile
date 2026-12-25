.PHONY: help up up-tools down logs build test client server-local clean

help:
	@echo "Obliviongram Developer Commands:"
	@echo "  make up            - Build and start PostgreSQL + Obliviongram Server in Docker"
	@echo "  make up-tools      - Start stack plus Adminer DB UI at http://localhost:8080"
	@echo "  make down          - Stop and remove Docker containers (preserves volumes)"
	@echo "  make logs          - Follow live Docker server & database logs"
	@echo "  make client        - Launch the JavaFX 21 desktop client"
	@echo "  make server-local  - Run the server locally against Homebrew PostgreSQL"
	@echo "  make test          - Run all unit & live PostgreSQL integration tests"
	@echo "  make clean         - Clean Maven build artifacts"

up:
	docker compose up -d --build

up-tools:
	docker compose --profile tools up -d --build

down:
	docker compose down

logs:
	docker compose logs -f server postgres

build:
	mvn clean package -DskipTests

test:
	mvn clean verify

client:
	./run-client.sh

server-local:
	./run-server.sh

clean:
	mvn clean
