---
name: jira-create-issue
description: >-
  Connects to a Jira MCP server (Atlassian Rovo MCP) and creates a Jira issue
  (Bug, Task, Story, etc.). Use this skill when the user asks to create, file,
  raise, or log a Jira ticket/issue/bug/story, or to turn a problem or TODO
  into a Jira issue.
---

# Jira: Create Issue via MCP

Creates issues through the Atlassian MCP server. The skill never stores
credentials; authentication is handled by the MCP server (OAuth in the browser,
or an API token supplied via an environment variable).

## 1. Ensure the Jira MCP server is connected

Check whether Jira tools are available (names look like `createJiraIssue`,
`getVisibleJiraProjects`, `getAccessibleAtlassianResources`). Tool names can
differ by server version; always inspect the real tool schema before calling.

If no Jira MCP server is configured, add one to `~/.gemini/config/mcp_config.json`
using a config from [mcp_config.example.json](./resources/mcp_config.example.json):

- **Option A (recommended): Atlassian remote MCP** - `https://mcp.atlassian.com/v1/mcp`
  (Streamable HTTP). On first use the user completes OAuth in the browser.
  If the client only supports stdio, use the `mcp-remote` bridge variant.
- **Option B: community `mcp-atlassian`** (stdio, API token). The user must set
  `JIRA_URL`, `JIRA_USERNAME`, `JIRA_API_TOKEN` in their own environment.

Then ask the user to restart/reload the agent so tools get discovered. If a
secret is needed, **do not ask for it in chat** - tell the user to set it in
their own terminal/environment.

## 2. Collect the required fields

Confirm with the user (ask only for what's missing, don't invent):

| Field | Notes |
|-------|-------|
| Project key | e.g. `HELP`. If unknown, list projects (`getVisibleJiraProjects`) and let the user pick. |
| Issue type | `Bug`, `Task`, `Story`, `Epic`. Validate against the project's allowed types (`getJiraProjectIssueTypesMetadata`). |
| Summary | One line, <= 100 chars, specific and actionable. |
| Description | Use the template below. |
| Optional | Priority, labels, assignee (resolve with `lookupJiraAccountId`), component, parent/epic. |

If several Atlassian sites are accessible, call `getAccessibleAtlassianResources`
to get the `cloudId` of the right site (ask the user if ambiguous).

## 3. Description template

```
h3. Context
<why this matters / where it was observed>

h3. Steps to reproduce   (Bug only)
# ...

h3. Expected vs actual   (Bug only)
*Expected:* ...
*Actual:* ...

h3. Acceptance criteria  (Story/Task)
* ...
```

Check the server schema: newer versions accept Markdown for `description`;
use that format if the tool says so. Never paste secrets or personal data.

## 4. Create and verify

1. **Show the user the final payload** (project, type, summary, description,
   extras) and get confirmation. Creating issues is visible to others and is
   not easily undone.
2. Call the create tool (e.g. `createJiraIssue`) with `cloudId`,
   `projectKey`, `issueTypeName`, `summary`, `description`, plus optional fields.
3. Verify: read the returned issue key (e.g. `HELP-123`) and, if available,
   fetch it with `getJiraIssue`. Report the key and URL
   `https://<site>.atlassian.net/browse/<KEY>` to the user.

## Error handling

- **401/403 / auth required**: have the user re-authorize the MCP server; do not retry in a loop.
- **"Field X is required" / invalid issue type**: fetch create metadata for the
  project and issue type, then ask the user for the missing values.
- **Tools not found**: the server is not connected; go back to step 1.
- Never create duplicates after a failure: search (`searchJiraIssuesUsingJql`)
  for the summary before retrying.

## Linking with commits

Suggest including the new key in the next commit footer (`Refs: HELP-123`),
see the `git-commit-message` skill.
