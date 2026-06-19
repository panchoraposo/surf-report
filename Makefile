.PHONY: help ui-install ui-dev ui-build services-build services-test

help:
	@echo "Targets:"
	@echo "  ui-install   - npm install en ui/dashboard"
	@echo "  ui-dev       - levantar UI en modo dev"
	@echo "  ui-build     - build UI"
	@echo "  services-build - compilar todos los servicios Quarkus"
	@echo "  services-test  - tests unitarios de servicios Quarkus"

ui-install:
	cd ui/dashboard && npm install

ui-dev:
	cd ui/dashboard && npm run dev

ui-build:
	cd ui/dashboard && npm run build

services-build:
	for d in services/*; do \
	  if [ -f $$d/mvnw ]; then (cd $$d && ./mvnw -q package -DskipTests); fi; \
	done

services-test:
	for d in services/*; do \
	  if [ -f $$d/mvnw ]; then (cd $$d && ./mvnw -q test); fi; \
	done

