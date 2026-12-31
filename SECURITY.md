# Security Policy

[Back to the main page](README.md)

## Supported versions

Only the latest version on the `main` branch receives security fixes.

## Report a security problem

**Please do not report security problems in a public issue.** That would tell others about the problem before it is
fixed.

Report it privately instead:

1. Open the **Security** tab of this repository on GitHub.
2. Click **Report a vulnerability**.
3. Describe what you found, how to repeat it, and what someone could do with it.

Do not include real passwords, keys or personal information.

We will reply as soon as we can, and tell you when the problem is fixed. This is a small project, so please allow some
time.

## Examples of security problems

- A question sent with `allowCloud: false` that reaches an online service
- An API key written to the log, an error message or the database
- Text from a model that runs as code on the chat page

## Using this project safely

This is a learning project. Before using it with real data:

- **Keep keys out of the code.** Use environment variables. If a key was ever committed, delete it at the service and
  create a new one, because the old one stays in the Git history.
- **Keep the address `127.0.0.1`.** The gateway has no login, so anyone who can reach it can use it, and spend your
  limits or money. Add a login and HTTPS before you open it to other computers.
- **Set `cloud: true` for every online service.** The privacy rule depends on this setting.
- **Read each service's terms.** Free plans often use your questions to improve their products.
