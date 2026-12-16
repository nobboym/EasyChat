# EasyChat command, permission and API reference

Paper · v1.9.0 · [nob_boy](https://github.com/nobboym) · [Setup](README.md) · [Latest release](https://github.com/nobboym/EasyChat/releases/latest)

[Commands](#commands) · [Permissions](#permissions) · [Integrations and API](#integrations-and-api) · [Placeholders](#placeholders)

## Commands

Players can preview a format without editor access. Use `EasyChat.Admin` for status, editing and reloads. Color and formatting codes have separate wildcards.

### Registered commands

| Command | Aliases | Base access |
| --- | --- | --- |
| `/easychat` | — | See actions |
| `/mention` | — | See actions |
| `/ignore` | — | See actions |

### Actions

Use the base permission above together with the action permission where both apply.

| Usage | Action permission | Purpose |
| --- | --- | --- |
| `/easychat help` | Public | View help or preview chat formatting. |
| `/easychat preview` | Public | View help or preview chat formatting. |
| `/easychat status` | `EasyChat.Admin` | Check settings, edit chat or reload files. |
| `/easychat editor` | `EasyChat.Admin` | Check settings, edit chat or reload files. |
| `/easychat reload` | `EasyChat.Admin` | Check settings, edit chat or reload files. |
| `/mention [on\|off\|status]` | Public | Manage mention notifications. |
| `/ignore add <player>` | Public | Manage your personal ignore list. |
| `/ignore remove <player>` | Public | Manage your personal ignore list. |
| `/ignore toggle <player>` | Public | Manage your personal ignore list. |
| `/ignore list` | Public | Manage your personal ignore list. |

## Permissions

In [plugin.yml](src/main/resources/plugin.yml), `true` grants a node by default, `op` grants it to operators and `false` requires an explicit or inherited grant. Runtime entries are checked in code without a separate descriptor default.

| Node or pattern | Default or source | Purpose |
| --- | --- | --- |
| `EasyChat.Admin` | `op` | Edit and reload chat settings |
| `EasyChat.Admin.BadwordAlert` | `op` | Receive staff alerts for filtered words |
| `EasyChat.Chat.joinmsg` | `true` | Show the configured announcement on join. |
| `EasyChat.Chat.leavemsg` | `true` | Show the configured announcement on disconnect. |
| `EasyChat.Bypass.cooldown` | `op` | Skip the delay between messages. |
| `EasyChat.Bypass.Caps` | `op` | Bypass the caps rule. |
| `EasyChat.Bypass.Filter` | `false` | Bypass the word filter. |
| `EasyChat.Color.*` | `false` | Use all legacy color codes |
| `EasyChat.Format.*` | `false` | Use all legacy formatting codes |
| `EasyChat.Death.custom` | `op` | Use the configured death message. |
| `EasyChat.Kill.custom` | `op` | Use the configured kill message. |
| `EasyChat.API.Use` | `false` | Declared only. API access uses plugin registration. |
| `EasyChat.Admin.API` | `op` | Declared only. API access uses plugin registration. |
| `EasyChat.Color.&0` | `false` | Allow &0 in chat. |
| `EasyChat.Color.&1` | `false` | Allow &1 in chat. |
| `EasyChat.Color.&2` | `false` | Allow &2 in chat. |
| `EasyChat.Color.&3` | `false` | Allow &3 in chat. |
| `EasyChat.Color.&4` | `false` | Allow &4 in chat. |
| `EasyChat.Color.&5` | `false` | Allow &5 in chat. |
| `EasyChat.Color.&6` | `false` | Allow &6 in chat. |
| `EasyChat.Color.&7` | `false` | Allow &7 in chat. |
| `EasyChat.Color.&8` | `false` | Allow &8 in chat. |
| `EasyChat.Color.&9` | `false` | Allow &9 in chat. |
| `EasyChat.Color.&a` | `false` | Allow &a in chat. |
| `EasyChat.Color.&b` | `false` | Allow &b in chat. |
| `EasyChat.Color.&c` | `false` | Allow &c in chat. |
| `EasyChat.Color.&d` | `false` | Allow &d in chat. |
| `EasyChat.Color.&e` | `false` | Allow &e in chat. |
| `EasyChat.Color.&f` | `false` | Allow &f in chat. |
| `EasyChat.Format.&k` | `false` | Allow &k in chat. |
| `EasyChat.Format.&l` | `false` | Allow &l in chat. |
| `EasyChat.Format.&m` | `false` | Allow &m in chat. |
| `EasyChat.Format.&n` | `false` | Allow &n in chat. |
| `EasyChat.Format.&o` | `false` | Allow &o in chat. |
| `EasyChat.Format.&r` | `false` | Allow &r in chat. |
| `group.admin` | Runtime | Select the admin format when the rank hook is unavailable. |
| `rank.admin` | Runtime | Select the admin format when the rank hook is unavailable. |
| `group.iron` | Runtime | Select the iron format when the rank hook is unavailable. |
| `rank.iron` | Runtime | Select the iron format when the rank hook is unavailable. |

## Integrations and API

| Service | Role | Details |
| --- | --- | --- |
| `LuckPerms` | Optional | Primary group and rank metadata. |
| `Vault` | Optional | Chat prefixes, suffixes and economy integration. |
| `PlaceholderAPI` | Optional | Resolves external placeholders and publishes mention and ignore values. |

Get `local.easychat.Main#getApiManager()` on the server thread. Add the exact plugin name to `api.allowed-plugins`, then call `registerPlugin(this)` with the enabled plugin instance. External messages and word registrations check the registered plugin.

### [`local.easychat.Main`](src/main/java/Main.java)

~~~java
APIManager getApiManager();
~~~

### [`local.easychat.APIManager`](src/main/java/APIManager.java)

~~~java
boolean registerPlugin(Plugin owner);
boolean isRegistered(Plugin owner);
boolean registerBadWord(String word, Plugin caller);
boolean unregisterBadWord(String word, Plugin caller);
void sendExternalMessage(String pluginName, String displayPrefix, String message);
void sendMessageToPlayer( Player target, String pluginName, String displayPrefix, String message);
void broadcastMessage(String pluginName, String message);
String processText(String text, Player player);
String processText(String text, Player player, Player killer);
boolean isMentionEnabled(Player player);
void toggleMention(Player player);
boolean ignorePlayer(Player viewer, Player target);
boolean unignorePlayer(Player viewer, Player target);
boolean isIgnored(Player viewer, Player target);
Set<UUID> getIgnoredPlayers(Player viewer);
Set<String> getRegisteredPlugins();
~~~

## Placeholders

Local tokens only work in the corresponding plugin templates. Their available values depend on the event or menu.

| Token or pattern | Provider | Value |
| --- | --- | --- |
| `%easychat_mentions%` | PlaceholderAPI | Mention notification setting. |
| `%easychat_ignored_count%` | PlaceholderAPI | Number of ignored players. |

### Local template tokens

`{badword}`, `{balance}`, `{group}`, `{killer_displayname}`, `{killer}`, `{message}`, `{money}`, `{player_displayname}`, `{player_health}`, `{player_max_health}`, `{player_world}`, `{players}`, `{player}`, `{prefix_space}`, `{prefix}`, `{rank_color}`, `{suffix}`, `{time}`, `{value}`

[Back to setup](README.md) · [All plugins by nob_boy](https://github.com/nobboym)
