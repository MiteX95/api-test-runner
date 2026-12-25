# API Test Runner

Write API tests as YAML files. The runner sends the requests, checks the responses, and reports pass/fail.

## Requirements
- Java 17+
- Maven

## Run
```
mvn compile exec:java -Dexec.args="tests"
```
`tests` can be a folder (all `.yaml`/`.yml` files inside) or a single file.
A JSON report is saved to `reports/report.json`. Exit code is 1 if any test fails.

## Test file format
```yaml
suite: Posts API
baseUrl: https://jsonplaceholder.typicode.com
tests:
  - name: Get a single post
    request:
      method: GET
      path: /posts/1
    expect:
      status: 200
      body:
        id: 1
```
- `expect.body` is a subset match: listed fields must match, extra fields in the response are ignored.

## Roadmap
- v2: variables and chaining (`${token}`), `--env` option, GitHub Actions
- v3: Spring Boot dashboard, Selenium web steps
