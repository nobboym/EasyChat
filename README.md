# EasyChat

**Minecraft Paper plugin** · Java 21 · v1.9.0 · [nob_boy](https://github.com/nobboym)

[Download the latest JAR](https://github.com/nobboym/EasyChat/releases/latest) · [Commands, permissions and API](REFERENCE.md) · [All plugins](https://github.com/nobboym)

**Rank-based chat, mentions, filters and ignore lists.** Format chat by rank and give players control over mentions and ignore lists. Server staff can preview formats, set cooldowns and choose what happens when a message matches a filtered word.

## Using EasyChat

Use `/mention on` or `/mention off` to control notifications. `/ignore add <player>` and `/ignore list` manage your personal list.

Open `/easychat editor` or run `/easychat preview` to check a format. Apply file changes with `/easychat reload`. Staff settings require `EasyChat.Admin`.

## Configuration

Configure ranks, chat formats and shortcuts in `config.yml`. Use `messages.yml` for player feedback and `badwords.yml` for the filter list.

[badwords.yml](src/main/resources/badwords.yml) · [config.yml](src/main/resources/config.yml) · [messages.yml](src/main/resources/messages.yml)

## Build and install

Optional integrations include LuckPerms for ranks, Vault for chat metadata and balances and PlaceholderAPI for server-defined formats.

1. Install JDK 21 and Gradle 8.12.
2. Run `gradle build` from the repository root.
3. Copy the JAR from `build/libs/` to the Paper `plugins/` directory and restart the server.
