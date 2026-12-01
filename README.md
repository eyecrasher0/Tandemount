# Tandemount

[GitHub Releases](https://github.com/eyecrasher0/Tandemount/releases) ·
[Modrinth (pending)](https://modrinth.com/project/tandemount) ·
[CurseForge Mods](https://www.curseforge.com/projects/1802613) ·
[CurseForge Plugins](https://www.curseforge.com/projects/1802617)

CurseForge availability depends on moderation.

<img src="branding/icon.png" width="128" height="128" alt="Tandemount">

Tandemount adds a rear seat to tamed, saddled horses on Minecraft servers.
The driver steers and jumps with the usual controls while a friend rides
behind. Share one horse on a trip between villages or give someone a lift
back to base.

To join a ride, right-click an occupied horse with an empty hand. The
passenger can look around and use Sneak (Shift by default) to get off while
the driver stays mounted.

## Choose your server build

For Tandemount 1.0.1, see [Geyser setup and verified downloads](docs/INSTALL.md#bedrock-edition-through-geyser).

The table below lists Tandemount 1.0.0 builds. Select your exact Minecraft
release and server platform, put the matching JAR in the indicated folder,
and restart the server. Players can join with an unmodified Java Edition client.

| Minecraft | Server mods (`mods/`) | Server plugins (`plugins/`) |
| --- | --- | --- |
| 1.7.10 | [Forge][forge-1.7.10] | [Paper][bukkit-1.7.10] |
| 1.8.9 | [Forge][forge-1.8.9] | — |
| 1.12.2 | [Forge][forge-1.12.2] | [Paper, Spigot][bukkit-1.12.2] |
| 1.16.5 | [Fabric][fabric-1.16.5] · [Forge][forge-1.16.5] | [Paper, Purpur][bukkit-1.16.5] |
| 1.17 | [Fabric][fabric-1.17] | [Paper, Purpur][bukkit-1.17] |
| 1.17.1 | [Fabric][fabric-1.17.1] · [Forge][forge-1.17.1] | [Paper, Purpur][bukkit-1.17.1] |
| 1.18 | [Fabric][fabric-1.18] · [Forge][forge-1.18] | [Paper, Purpur][bukkit-1.18] |
| 1.18.1 | [Fabric][fabric-1.18.1] · [Forge][forge-1.18.1] | [Paper, Purpur][bukkit-1.18.1] |
| 1.18.2 | [Fabric][fabric-1.18.2] · [Forge][forge-1.18.2] | [Paper, Purpur][bukkit-1.18.2] |
| 1.19 | [Fabric][fabric-1.19] · [Forge][forge-1.19] | [Paper, Purpur][bukkit-1.19] |
| 1.19.1 | [Fabric][fabric-1.19.1] · [Forge][forge-1.19.1] | [Paper, Purpur][bukkit-1.19.1] |
| 1.19.2 | [Fabric][fabric-1.19.2] · [Forge][forge-1.19.2] | [Paper, Purpur][bukkit-1.19.2] |
| 1.19.3 | [Fabric][fabric-1.19.3] · [Forge][forge-1.19.3] | [Paper, Purpur][bukkit-1.19.3] |
| 1.19.4 | [Fabric][fabric-1.19.4] · [Forge][forge-1.19.4] | [Paper, Purpur, Folia][bukkit-1.19.4] |
| 1.20 | [Fabric][fabric-1.20] · [Forge][forge-1.20] | [Paper, Purpur][bukkit-1.20] |
| 1.20.1 | [Fabric][fabric-1.20.1] · [Forge][forge-1.20.1] · [NeoForge][neoforge-1.20.1] | [Paper, Purpur, Folia][bukkit-1.20.1] |
| 1.20.2 | [Fabric][fabric-1.20.2] · [Forge][forge-1.20.2] · [NeoForge][neoforge-1.20.2] | [Paper, Purpur, Folia][bukkit-1.20.2] |
| 1.20.3 | [Fabric][fabric-1.20.3] · [Forge][forge-1.20.3] · [NeoForge][neoforge-1.20.3] | [Spigot][bukkit-1.20.3] |
| 1.20.4 | [Fabric][fabric-1.20.4] · [Forge][forge-1.20.4] · [NeoForge][neoforge-1.20.4] | [Paper, Purpur, Folia][bukkit-1.20.4] |
| 1.20.5 | [Fabric][fabric-1.20.5] · [NeoForge][neoforge-1.20.5] | [Paper][bukkit-1.20.5] |
| 1.20.6 | [Fabric][fabric-1.20.6] · [Forge][forge-1.20.6] · [NeoForge][neoforge-1.20.6] | [Paper, Purpur, Folia][bukkit-1.20.6] |
| 1.21 | [Fabric][fabric-1.21] · [Forge][forge-1.21] · [NeoForge][neoforge-1.21] | [Paper, Spigot, Purpur][bukkit-1.21] |
| 1.21.1 | [Fabric][fabric-1.21.1] · [Forge][forge-1.21.1] · [NeoForge][neoforge-1.21.1] | [Paper, Spigot, Purpur][bukkit-1.21.1] |
| 1.21.2 | [Fabric][fabric-1.21.2] · [NeoForge][neoforge-1.21.2] | [Spigot][bukkit-1.21.2] |
| 1.21.3 | [Fabric][fabric-1.21.3] · [Forge][forge-1.21.3] · [NeoForge][neoforge-1.21.3] | [Paper, Spigot, Purpur][bukkit-1.21.3] |
| 1.21.4 | [Fabric][fabric-1.21.4] · [Forge][forge-1.21.4] · [NeoForge][neoforge-1.21.4] | [Paper, Spigot, Purpur, Folia][bukkit-1.21.4] |
| 1.21.5 | [Fabric][fabric-1.21.5] · [Forge][forge-1.21.5] · [NeoForge][neoforge-1.21.5] | [Paper, Spigot, Purpur, Folia][bukkit-1.21.5] |
| 1.21.6 | [Fabric][fabric-1.21.6] · [Forge][forge-1.21.6] · [NeoForge][neoforge-1.21.6] | [Paper, Spigot, Purpur, Folia][bukkit-1.21.6] |
| 1.21.7 | [Fabric][fabric-1.21.7] · [Forge][forge-1.21.7] · [NeoForge][neoforge-1.21.7] | [Paper, Spigot, Purpur][bukkit-1.21.7] |
| 1.21.8 | [Fabric][fabric-1.21.8] · [Forge][forge-1.21.8] · [NeoForge][neoforge-1.21.8] | [Paper, Spigot, Purpur, Folia][bukkit-1.21.8] |
| 1.21.9 | [Fabric][fabric-1.21.9] · [Forge][forge-1.21.9] · [NeoForge][neoforge-1.21.9] | [Paper, Spigot, Purpur][bukkit-1.21.9] |
| 1.21.10 | [Fabric][fabric-1.21.10] · [Forge][forge-1.21.10] · [NeoForge][neoforge-1.21.10] | [Paper, Spigot, Purpur][bukkit-1.21.10] |
| 1.21.11 | [Fabric][fabric-1.21.11] · [Forge][forge-1.21.11] · [NeoForge][neoforge-1.21.11] | [Paper, Spigot, Purpur, Folia][bukkit-1.21.11] |
| 26.1 | [Fabric][fabric-26.1] · [Forge][forge-26.1] · [NeoForge][neoforge-26.1] | [Spigot][bukkit-26.1] |
| 26.1.1 | [Fabric][fabric-26.1.1] · [Forge][forge-26.1.1] · [NeoForge][neoforge-26.1.1] | [Paper, Spigot][bukkit-26.1.1] |
| 26.1.2 | [Fabric][fabric-26.1.2] · [Forge][forge-26.1.2] · [NeoForge][neoforge-26.1.2] | [Paper, Spigot, Purpur, Folia][bukkit-26.1.2] |
| 26.2 | [Fabric][fabric-26.2] · [Forge][forge-26.2] · [NeoForge][neoforge-26.2] | [Paper, Spigot, Purpur, Folia][bukkit-26.2] |
| 26.3 | [Fabric][fabric-26.3] · [Forge][forge-26.3] · [NeoForge][neoforge-26.3] | [Paper][paper-26.3] |

The release includes corresponding sources, runtime verification reports, and
SHA-256 checksums. [GitHub release](https://github.com/eyecrasher0/Tandemount/releases/tag/tandemount-1.0.0)

The build target matrix records available upstream platforms and Java
requirements for each Minecraft release. [Build targets](BACKPORTS.md)

[bukkit-1.12.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.12.2.jar
[bukkit-1.16.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.16.5.jar
[bukkit-1.17]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.17.jar
[bukkit-1.17.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.17.1.jar
[bukkit-1.18]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.18.jar
[bukkit-1.18.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.18.1.jar
[bukkit-1.18.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.18.2.jar
[bukkit-1.19]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.19.jar
[bukkit-1.19.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.19.1.jar
[bukkit-1.19.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.19.2.jar
[bukkit-1.19.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.19.3.jar
[bukkit-1.19.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.19.4.jar
[bukkit-1.20]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.20.jar
[bukkit-1.20.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.20.1.jar
[bukkit-1.20.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.20.2.jar
[bukkit-1.20.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.20.3.jar
[bukkit-1.20.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.20.4.jar
[bukkit-1.20.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.20.5.jar
[bukkit-1.20.6]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.20.6.jar
[bukkit-1.21]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.jar
[bukkit-1.21.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.1.jar
[bukkit-1.21.10]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.10.jar
[bukkit-1.21.11]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.11.jar
[bukkit-1.21.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.2.jar
[bukkit-1.21.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.3.jar
[bukkit-1.21.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.4.jar
[bukkit-1.21.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.5.jar
[bukkit-1.21.6]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.6.jar
[bukkit-1.21.7]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.7.jar
[bukkit-1.21.8]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.8.jar
[bukkit-1.21.9]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.21.9.jar
[bukkit-1.7.10]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B1.7.10.jar
[bukkit-26.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B26.1.jar
[bukkit-26.1.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B26.1.1.jar
[bukkit-26.1.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B26.1.2.jar
[bukkit-26.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B26.2.jar
[fabric-1.16.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.16.5.jar
[fabric-1.17]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.17.jar
[fabric-1.17.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.17.1.jar
[fabric-1.18]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.18.jar
[fabric-1.18.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.18.1.jar
[fabric-1.18.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.18.2.jar
[fabric-1.19]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.19.jar
[fabric-1.19.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.19.1.jar
[fabric-1.19.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.19.2.jar
[fabric-1.19.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.19.3.jar
[fabric-1.19.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.19.4.jar
[fabric-1.20]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.20.jar
[fabric-1.20.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.20.1.jar
[fabric-1.20.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.20.2.jar
[fabric-1.20.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.20.3.jar
[fabric-1.20.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.20.4.jar
[fabric-1.20.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.20.5.jar
[fabric-1.20.6]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.20.6.jar
[fabric-1.21]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.jar
[fabric-1.21.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.1.jar
[fabric-1.21.10]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.10.jar
[fabric-1.21.11]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.11.jar
[fabric-1.21.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.2.jar
[fabric-1.21.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.3.jar
[fabric-1.21.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.4.jar
[fabric-1.21.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.5.jar
[fabric-1.21.6]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.6.jar
[fabric-1.21.7]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.7.jar
[fabric-1.21.8]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.8.jar
[fabric-1.21.9]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B1.21.9.jar
[fabric-26.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B26.1.jar
[fabric-26.1.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B26.1.1.jar
[fabric-26.1.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B26.1.2.jar
[fabric-26.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B26.2.jar
[fabric-26.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-fabric-1.0.0%2B26.3.jar
[forge-1.12.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.12.2.jar
[forge-1.16.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.16.5.jar
[forge-1.17.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.17.1.jar
[forge-1.18]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.18.jar
[forge-1.18.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.18.1.jar
[forge-1.18.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.18.2.jar
[forge-1.19]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.19.jar
[forge-1.19.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.19.1.jar
[forge-1.19.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.19.2.jar
[forge-1.19.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.19.3.jar
[forge-1.19.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.19.4.jar
[forge-1.20]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.20.jar
[forge-1.20.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.20.1.jar
[forge-1.20.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.20.2.jar
[forge-1.20.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.20.3.jar
[forge-1.20.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.20.4.jar
[forge-1.20.6]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.20.6.jar
[forge-1.21]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.jar
[forge-1.21.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.1.jar
[forge-1.21.10]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.10.jar
[forge-1.21.11]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.11.jar
[forge-1.21.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.3.jar
[forge-1.21.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.4.jar
[forge-1.21.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.5.jar
[forge-1.21.6]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.6.jar
[forge-1.21.7]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.7.jar
[forge-1.21.8]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.8.jar
[forge-1.21.9]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.21.9.jar
[forge-1.7.10]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.7.10.jar
[forge-1.8.9]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B1.8.9.jar
[forge-26.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B26.1.jar
[forge-26.1.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B26.1.1.jar
[forge-26.1.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B26.1.2.jar
[forge-26.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B26.2.jar
[forge-26.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-forge-1.0.0%2B26.3.jar
[neoforge-1.20.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.20.1.jar
[neoforge-1.20.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.20.2.jar
[neoforge-1.20.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.20.3.jar
[neoforge-1.20.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.20.4.jar
[neoforge-1.20.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.20.5.jar
[neoforge-1.20.6]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.20.6.jar
[neoforge-1.21]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.jar
[neoforge-1.21.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.1.jar
[neoforge-1.21.10]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.10.jar
[neoforge-1.21.11]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.11.jar
[neoforge-1.21.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.2.jar
[neoforge-1.21.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.3.jar
[neoforge-1.21.4]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.4.jar
[neoforge-1.21.5]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.5.jar
[neoforge-1.21.6]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.6.jar
[neoforge-1.21.7]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.7.jar
[neoforge-1.21.8]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.8.jar
[neoforge-1.21.9]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B1.21.9.jar
[neoforge-26.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B26.1.jar
[neoforge-26.1.1]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B26.1.1.jar
[neoforge-26.1.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B26.1.2.jar
[neoforge-26.2]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B26.2.jar
[neoforge-26.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-neoforge-1.0.0%2B26.3.jar
[paper-26.3]: https://github.com/eyecrasher0/Tandemount/releases/download/tandemount-1.0.0/tandemount-bukkit-1.0.0%2B26.3.jar

## Administrator settings

- `/tandemount` opens the seat controls and lists commands.
- `/tandemount status` shows the active settings.
- `/tandemount reload` applies changes from the configuration file.
- `/tandemount reset` restores the default seat position, 0.8125 blocks above
  the horse's feet and 0.5 blocks behind its center. On Bukkit it preserves
  the enabled setting, debug logging, and world exclusions. On Fabric, Forge,
  and NeoForge it also enables shared riding, turns debug logging off, and
  clears excluded dimensions.

Plugins use `plugins/Tandemount/config.yml` with the `tandemount.admin`
permission. Mods use `config/tandemount.properties` with operator permissions.
The configuration can exclude specific worlds or dimensions.
[Installation and commands](docs/INSTALL.md).

## Build

| Sources | Build |
| --- | --- |
| [Bukkit](bukkit) | `make plugin` |
| [Fabric](fabric) | `make fabric` |
| [Forge](forge) | `make forge` for modern targets or `make legacy` for 1.7.10, 1.8.9 and 1.12.2 |
| [NeoForge](neoforge) | `make neoforge` |

Before running `make plugin`, set `JAVA8_HOME` to a Java 8 JDK and prepare the
Paper 1.12.2 SDK in the default cache or under `TANDEMOUNT_CACHE`.

```sh
python3 tools/cache_servers.py --platforms paper --versions 1.12.2 --bootstrap
make plugin
```

Compilation uses a JDK 9 or newer from `JAVA_HOME` or `javac` on `PATH`.
For a different Bukkit API, pass `--api` to `tools/plugin-build.py` along with
`--all` and a `--classpath` argument for each additional dependency.

Modern mod loaders share the riding code in [mod-common](mod-common).
Run `make test` for the build and release tooling tests. For exact builds and
disposable server tests, see the [modern mod guide](docs/MODERN_BUILD.md),
[legacy Forge guide](docs/LEGACY.md), and [plugin test guide](docs/PLUGIN_PORTAL_TEST.md).

## License

Created by **EyeCrasher** under the GNU General Public License, version 3 only
([GPL-3.0-only](LICENSE)). Published releases include corresponding source code
and checksums. [Implementation provenance](docs/PROVENANCE.md).
