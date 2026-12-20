# poc-helpdesk-ai

Spring Boot proof of concept for an AI-powered helpdesk.

## Agent skills

Project skills live in [`.agents/skills`](.agents/skills) and are discovered automatically by Antigravity.

| Skill | Purpose |
|-------|---------|
| [`git-commit-message`](.agents/skills/git-commit-message/SKILL.md) | Generates Conventional Commits messages from the actual diff. |
| [`jira-create-issue`](.agents/skills/jira-create-issue/SKILL.md) | Connects to the Atlassian (Jira) MCP server and creates issues. |

> No credentials are stored in this repo. Jira authentication is done through OAuth or your own environment variables
> (see `jira-create-issue/resources/mcp_config.example.json`).
