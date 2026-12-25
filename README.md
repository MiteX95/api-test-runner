# API Test Runner

![API tests](https://github.com/MiteX95/api-test-runner/actions/workflows/api-tests.yml/badge.svg)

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
mvn compile exec:java "-Dexec.args=tests/dummyjson/auth-flow.yaml"
```
Two reports are saved: `reports/report.html` (open it in a browser, easy to share) and `reports/report.json`. Exit code is 1 if any test fails.

To run against an environment:
```
mvn compile exec:java "-Dexec.args=tests/dummyjson --env dummyjson"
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

## More checks
Besides `status` and `body`, `expect` supports:
```yaml
    expect:
      status: 200
      maxTime: 500                      # response must arrive within 500 ms
      headers:
        Content-Type: application/json  # header value must contain this text
      fields:                           # the field must exist and have this type
        id: number
        title: string
        tags: array
        author.name: string             # paths like data.user.id or items[0].id work
```
- Types: `string`, `number`, `boolean`, `array`, `object`, `null`, and `exists` (any value, including null).
- `fields` is useful when the value changes on every call (ids, dates, tokens) but the shape must stay the same.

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

## Project layout
```
tests/
  dummyjson/          test files for one API
  jsonplaceholder/
environments/
  dummyjson.yaml      same name as the test folder, so each API gets its own settings
  jsonplaceholder.yaml
.github/workflows/api-tests.yml
```

## Continuous integration
`.github/workflows/api-tests.yml` runs every test folder on each push to `main`, on pull requests, and on demand
(Actions tab > API tests > Run workflow). Each folder runs as its own job with its matching environment,
and the reports (HTML and JSON) are attached to the run as a downloadable artifact.

To add a new API: create `tests/<name>/`, `environments/<name>.yaml`, and add `<name>` to the `matrix.suite` list in the workflow.

Secrets for real APIs go in the repo's Settings > Secrets and variables > Actions, and are passed to the step as environment variables:
```yaml
      - name: Run tests
        env:
          STAGING_PASSWORD: ${{ secrets.STAGING_PASSWORD }}
        run: mvn -B compile exec:java "-Dexec.args=tests/staging --env staging"
```

## Unit tests
The tool's own logic (assertions, variables, secret hiding, YAML loading, and a full run against a small local server) is covered by JUnit tests:
```
mvn test
```
They need no internet. In GitHub Actions they run first, and the API tests only start if they pass.

## Security
- **Secrets are hidden in reports.** Failure messages often print the actual response value. Before anything is shown or saved,
  these values are replaced with `***`: anything read through `${env.NAME}`, and any variable whose name contains
  `token`, `secret`, `passw`, `api_key`, `credential` or `authorization` (including values saved with `save:`).
  Values shorter than 4 characters are not hidden.
- Keep real passwords out of the YAML files. Use `${env.NAME}` locally and repository secrets in GitHub Actions.
- The workflow only has read access to the repo (`permissions: contents: read`).
- Dependabot opens pull requests when Jackson or a GitHub Action has an update.
- Only run test files you wrote or trust: a test file can make the runner call any URL.

## Real-world example
`tests/restful-booker` covers login, create, read, update and delete on the public
Restful-Booker practice API. Run it with:

    mvn compile exec:java "-Dexec.args=tests/restful-booker --env restful-booker"

## Jar and tags
Build with `mvn package`, then run:

    java -jar target/api-test-runner.jar tests --tag smoke

Tag a test with `tags: [smoke]`. Tag the steps it depends on too.

Licensed under MIT.

## Roadmap
- v2: done
- v3: Spring Boot dashboard, Selenium web steps
