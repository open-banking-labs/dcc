.PHONY: gate test arch docs console e2e build run clean

test:
	./mvnw -q test

arch:
	./mvnw -q -pl dcc-bootstrap -am test -Dtest='*ArchitectureTest' -Dsurefire.failIfNoSpecifiedTests=false

docs:
	python3 scripts/check-docs.py

console:
	cd dcc-console && npm run build

gate: test arch docs console
	@echo "gate: OK"

e2e:
	bash scripts/e2e-jwt.sh

build:
	./mvnw -q -DskipTests package

run:
	./mvnw -q -pl dcc-bootstrap spring-boot:run

clean:
	./mvnw -q clean
