<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHTempBlocks

*Les blocs posés dans certaines régions WorldGuard disparaissent après un délai.*

<img src="https://img.shields.io/badge/Paper-26.3-f2a900?style=for-the-badge" alt="Paper 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Les blocs posés dans certaines régions WorldGuard disparaissent après un délai.

Utilisé sur : **Opale**.

## Dépendances

- Obligatoires : `WorldGuard`

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/shtempblocks reload` | — | Relit `config.yml` et `messages.yml`. `Delay` ne vaut que pour les blocs posés après le rechargement ; un fichier illisible laisse l'ancienne configuration en place. | `shtempblocks.admin.reload` |

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shtempblocks.admin` | Toutes les sous-commandes de `/shtempblocks`. | `op` |
| `shtempblocks.admin.reload` | Recharger la configuration. | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHTempBlocks/
├── <a href="src/main/resources/config.yml">config.yml</a>
├── <a href="src/main/resources/messages.yml">messages.yml</a>
└── temp_blocks.yml   blocs encore en place, écrit par le plugin (à ne pas modifier)
</pre>

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le jar est généré dans `target/`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
