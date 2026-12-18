# Security policy

## Supported versions

Only the latest 3.x release is supported. Please update to it before you report a problem.

## What the mod does

DRT Companion is a client-side Fabric mod. It writes files in your Minecraft folder (`drt-companion/` and
`config/drtcompanion.json`) and has no network code: it opens no connection, sends no data and has no account or
server of its own. It does not click, move or send anything for you in the game.

## Reporting a vulnerability

Report it privately through GitHub: open the **Security** tab of this repository and choose **Report a vulnerability**.
Please do not put the details in a public issue.

Include the mod version, what you found and how to reproduce it. You can expect an answer within a few days.

Examples that matter: the mod reading or writing outside its own folders, running code from a file it loads, or any
network traffic from the mod. Problems in Minecraft, Fabric or the Dungeon Realms server belong to their own projects.
