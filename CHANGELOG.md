# Changelog

## 1.0.2

- Add Minecraft 26.4 and 26.4.1 for Fabric, Forge, NeoForge, Paper, and
  Purpur, plus Spigot for 26.4.1.
- Bring the fixes below to every earlier supported release. Forge 1.7.10,
  1.8.9, and 1.12.2 stay on 1.0.0, because nothing changed for them.
- Add tested Spigot support for 1.16.5 to 1.20.2 and 1.20.4.
- Mods: keep `/tandemount` available after the vanilla `/reload` command.
- Mods: with debug logging on, write why a second rider was declined and why
  a shared ride ended.
- Plugin: a packet setup failure now affects only the player it happened to.
  Previously it turned the seat off for the whole server.
- Plugin: look up native methods once instead of on every packet and tick.
- Geyser does not support Minecraft 26.4 yet, so the mod files for 26.4 and
  26.4.1 have no Bedrock support and the plugin is untested with Bedrock there.
- Known issue: NeoForge 26.4 and 26.4.1 betas sometimes drop players without
  mods while they join, even on a server without Tandemount. Joining again
  usually works.

## 1.0.1

- Show the rear rider to Bedrock players using a local Geyser installation.
  The server still manages the native horse, both riders, and the ordinary
  dismount and portal rules.
  [Geyser setup and verified downloads](docs/INSTALL.md#bedrock-edition-through-geyser)
- Send the projected seat to observers who enter tracking range mid-ride.
  The seat follows its passenger during the ride and retires on dismount.

## 1.0.0

- Published 93 server mod builds across all 38 supported Minecraft releases.
  Bukkit downloads cover 37 Minecraft releases.
- Added a Paper 1.7.10 build with stable idle horses and restored passenger
  collision after dismount.
- Published verified builds for Forge 1.7.10, 1.8.9, and 1.12.2, and a shared
  Bukkit JAR for Paper and Spigot 1.12.2.
- Published verified Fabric and Forge builds for 1.16.5, 1.19.4, 1.20.6,
  1.21.1, and 26.3, plus NeoForge builds for 1.20.6, 1.21.1, and 26.3.
- Published verified Bukkit builds for Paper, Purpur, and Folia 1.19.4 and for
  Paper 26.3.
- Added Fabric and Forge builds for 1.17.1 and 1.18.2, Paper and Purpur
  for 1.18.2, Paper, Purpur, and Folia for 1.20.6, and all three mod
  loaders and four server cores for 1.21.11 and 26.2.
  [Release assets and evidence](https://github.com/eyecrasher0/Tandemount/releases/tag/tandemount-1.0.0)

- Independent server-side implementation by EyeCrasher under GPL-3.0-only.
- Two players share an ordinary adult, tamed, saddled horse; the first rider
  keeps the native horse controls.
- Separate vertical and rear adjustments in 1/16-block steps, immediate saving,
  reload, reset, enable/disable, and permission checks.
- Separate plugin and mod artifacts for exact Minecraft releases, with native
  loader/core verification and hash-bound release evidence.
- Paper 26.3: the second rider reaches the Nether portal exit at the correct
  height. World changes end the second seat and leave that rider unmounted;
  the driver and horse keep their ordinary native transfer.

Additional backports are tracked in the [build target matrix](BACKPORTS.md).
