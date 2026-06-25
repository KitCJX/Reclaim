# Reclaim

Reclaim is a Java Paper plugin for Minecraft/Paper `1.26.2`. When a player dies, their inventory and experience are stored in a protected `Lost Vault`. On respawn, the player receives a `Compass of Return` pointing to the vault.

Reclaim depends on `CJXCore` for shared CJX plugin text styling.

## Project Structure

```text
Reclaim/
├── .gitignore
├── build.gradle
├── gradle/wrapper
│   ├── gradle-wrapper.jar
│   └── gradle-wrapper.properties
├── gradlew
├── gradlew.bat
├── README.md
├── settings.gradle
└── src/main
    ├── java/me/cjx/deathchest
    │   ├── CookieListener.java
    │   ├── DeathChest.java
    │   ├── DeathChestCommand.java
    │   ├── DeathChestListener.java
    │   ├── DeathChestManager.java
    │   ├── DeathChestPlugin.java
    │   ├── DeathCompassUtil.java
    │   ├── ExperienceUtil.java
    │   ├── MessageUtil.java
    │   └── SafeLocationFinder.java
    └── resources
        ├── config.yml
        └── plugin.yml
```

## Build

Requirements:

- Java 25+
- Gradle wrapper from this repository
- `CJXCore` checked out next to this repository
- Paper API dependency access from `https://repo.papermc.io/repository/maven-public/`

Expected local checkout layout:

```text
MinecraftPlugins/
├── CJXCore/
└── Reclaim/
```

Build from the `Reclaim` repository root:

```bash
./gradlew clean build
```

The plugin jar will be created in:

```text
build/libs/Reclaim-1.0.0.jar
```

Copy the Reclaim jar and the CJXCore jar into your Paper server `plugins/` folder and restart the server.

## Features

- Stores player storage inventory, armor, offhand, and experience on death.
- Prevents normal item and EXP drops after a lost vault is successfully created.
- Places the vault at a safe nearby block and falls back to the highest safe block at the death X/Z.
- Uses a second adjacent chest if the contents do not fit in one vault.
- Stores positive experience in a custom `Material.COOKIE` named `Cookie of Lost Knowledge`.
- Uses `PersistentDataContainer` on cookies, compasses, and chest tile states.
- Uses Adventure `Component` chat and item names with a Mineplex-inspired colored prefix style.
- Spawns a `TextDisplay` marker above active lost vaults.
- Warns players how long their latest vault has before cleanup.
- Shows an actionbar distance tracker while holding the `Compass of Return`.
- Protects lost vaults from non-owners, explosions, fire, pistons, hoppers, and other automated inventory moves.
- Gives a `Compass of Return` after respawn and through `/reclaim compass`.
- Persists active lost vaults in `plugins/Reclaim/deathchests.yml`.

## Commands

```text
/reclaim locate
/reclaim compass
/reclaim list
/reclaim list all
/reclaim list <player>
/reclaim tp
/reclaim tp <player>
/reclaim extend [days]
/reclaim recover [days]
/reclaim remove <player>
```

`locate` shows your latest active lost vault coordinates.

`compass` gives a replacement compass if you do not already have one for your latest lost vault.

`list` shows a player's own active lost vaults. Admins can use `list all` or `list <player>`.

`tp` teleports a player to their latest lost vault and can charge Money through `CJXCore`'s economy service. Admins can use `tp <player>`.

`extend [days]` lets a player buy extra expiry time for their latest active lost vault.

`recover [days]` lets a player recover an expired active lost vault before plugin cleanup removes its tracking.

`remove <player>` is an admin command that removes that player's active lost vault blocks and drops any remaining contents at the vault location.

Legacy aliases remain available: `/deathchest` and `/dcxp`.

## Permissions

```text
reclaim.use
reclaim.command.locate
reclaim.command.compass
reclaim.command.teleport
reclaim.command.extend
reclaim.command.recover
reclaim.admin
deathchest.use
deathchest.command.locate
deathchest.command.compass
deathchest.admin
deathchestxp.admin
```

The `deathchest.*` and `deathchestxp.admin` permissions remain as legacy aliases. Prefer `reclaim.*` for new server configs.

## Config

```yaml
search-radius: 6
allow-multiple-death-chests-per-player: false
chest-title: "Lost Vault"
cookie-name: "Cookie of Lost Knowledge"
compass-name: "Compass of Return"
auto-cleanup-days: 7
admin-can-open: true
marker-enabled: true
marker-height: 1.35
actionbar-tracker-enabled: true
economy:
  replacement-compass-cost: 25.00
  teleport-cost: 100.00
  extend-expiry-cost-per-day: 50.00
  recover-expired-cost: 500.00
  default-extend-days: 1
  default-recover-days: 1
```

When `allow-multiple-death-chests-per-player` is `false`, an older lost vault is unlocked and left in the world when a new one is created. This avoids deleting stored items silently.

`auto-cleanup-days` removes stale plugin tracking and protection for old vaults, but leaves the chest block and contents in the world.

## Claiming

When the owner opens the lost vault and removes all items, the chest is removed automatically, its data is removed from `deathchests.yml`, and the owner is sent:

```text
Lost vault claimed.
```

## Cookie Of Lost Knowledge

Vaults only include a `Cookie of Lost Knowledge` when the death stored positive experience. Right-click the cookie to restore the stored experience. Only the original owner can use the cookie. Other players are blocked.
