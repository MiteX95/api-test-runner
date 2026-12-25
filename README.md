# API Test Runner

Write API tests as YAML files. The runner sends the requests, checks the responses, and reports pass/fail.

## Requirements
- Java 17+
- Maven

## Run
```
mvn compile exec:java
```
By default it runs everything in the `tests` folder. To run another folder or a single file:
```
mvn compile exec:java "-Dexec.args=tests/auth-flow.yaml"
```
A JSON report is saved to `reports/report.json`. Exit code is 1 if any test fails.

To run against an environment:
```
mvn compile exec:java "-Dexec.args=tests --env demo"
```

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

## Variables and chaining
```yaml
variables:            # starting values, available in every test of the suite
  username: emilys

tests:
  - name: Log in
    request: { method: POST, path: /auth/login, body: { username: "${username}", password: "..." } }
    expect: { status: 200 }
    save:             # variable name: path in the JSON response
      token: accessToken

  - name: Use the token
    request:
      path: /auth/me
      headers:
        Authorization: "Bearer ${token}"
```
- `${name}` works in `path`, `headers`, request `body` and `expect.body`.
- Response paths look like `token`, `data.user.id` or `items[0].id`.
- Saved values are text. Inside a body, `"${id}"` stays a string.
- Variables live for one suite. A test that uses a variable that was never set fails with a clear message.
- Don't commit real passwords or tokens to GitHub.

## Environments
An environment is a YAML file in the `environments` folder, selected with `--env name`:
```yaml
# environments/staging.yaml
baseUrl: https://staging.example.com
variables:
  username: tester
  password: ${env.STAGING_PASSWORD}
```
- `baseUrl` replaces the `baseUrl` of every suite.
- `variables` are added to every suite and win over the suite's own values.
- `${env.NAME}` reads a variable set on your computer, so passwords stay out of GitHub.
  In PowerShell: `$env:STAGING_PASSWORD = "secret"`
- Starting values can use `${env.NAME}`, but not other test variables.
- An unknown environment name prints the list of available ones.

## Roadmap
- v2: GitHub Actions
- v3: Spring Boot dashboard, Selenium web steps
