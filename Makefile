.PHONY: gate test arch docs build run clean

test:
	./mvnw -q test

arch:
	./mvnw -q -pl dcc-domain test -Dtest='*ArchitectureTest' -Dsurefire.failIfNoSpecifiedTests=false

docs:
	python3 scripts/check-docs.py

gate: test docs
	@echo "gate: OK"

build:
	./mvnw -q -DskipTests package

run:
	./mvnw -q -pl dcc-bootstrap spring-boot:run

clean:
	./mvnw -q clean
