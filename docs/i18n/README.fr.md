<p align="center">
  <img src="../images/chrono/reminders.png" width="128" height="128" alt="">
  <img src="../images/chrono/notes.png" width="128" height="128" alt="">
  <img src="../images/chrono/calendar.png" width="128" height="128" alt="">
  <img src="../images/chrono/photos.png" width="128" height="128" alt="">
</p>

<h1 align="center">AirDone</h1>

<p align="center">
  <strong>Modifiez sur Android avec la même interface que Rappels d’Apple et retrouvez tout instantanément sur votre appareil Apple.</strong>
</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.zh-TW.md">繁體中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.es.md">Español</a> · <a href="README.ko.md">한국어</a> · <a href="README.it.md">Italiano</a> · <strong>Français</strong> · <a href="README.ar.md">العربية</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.de.md">Deutsch</a></p>

<p align="center">
  <img src="https://img.shields.io/badge/built%20with-Kotlin%20%C2%B7%20Rust-2e9ef7?style=flat-square&logo=rust&logoColor=white&labelColor=1d1f21" alt="built with Kotlin · Rust">
  <a href="https://github.com/lingqi0001/AirDone/releases/latest"><img src="https://img.shields.io/github/v/release/lingqi0001/AirDone?style=flat-square&color=2e9ef7&labelColor=1d1f21&label=release" alt="release"></a>
  <img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Wear%20OS-2e9ef7?style=flat-square&labelColor=1d1f21" alt="platforms Android · Wear OS">
  <a href="../../LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-2e9ef7?style=flat-square&labelColor=1d1f21" alt="license GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://github.com/lingqi0001/AirDone/releases/download/v0.1.1/chrono-reminders-0.1.1-10010.apk"><img src="../images/chrono/download-android.svg" width="40%" alt="Télécharger pour Android (APK)"></a>
  <a href="https://github.com/lingqi0001/AirDone/releases/latest/download/Reminders-Wear-OS.apk"><img src="../images/chrono/download-wear-os.svg" width="40%" alt="Télécharger pour Wear OS (APK)"></a>
  <br>
  <sub>APK · Android 10+ &nbsp; · &nbsp; Wear OS 3+</sub>
</p>

<table align="center">
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-home-scroll.webp" width="220" alt="Accueil et tags"><br><sub>Accueil et tags</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-list-reorder.webp" width="220" alt="Réorganiser les listes"><br><sub>Réorganiser listes</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-grid-reorder.webp" width="220" alt="Réorganiser la grille"><br><sub>Réorganiser grille</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-task-drag.webp" width="220" alt="Glisser entre sections"><br><sub>Entre sections</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-indent-swipe.webp" width="220" alt="Retrait et balayage"><br><sub>Retrait et balayage</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-context-menu.webp" width="220" alt="Menu contextuel"><br><sub>Menu contextuel</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-inline-edit.webp" width="220" alt="Édition rapide en ligne"><br><sub>Édition rapide</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-details-picker.webp" width="220" alt="Détails, calendrier et récurrence"><br><sub>Détails et sélecteurs</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-smart-sort.webp" width="220" alt="Tri intelligent"><br><sub>Tri intelligent</sub></td>
  </tr>
</table>

## Que puis-je faire sur Android ?

### Ajouter et gérer des rappels

| Type | Fonctionnalité | Pris en charge |
| --- | --- | :---: |
| Rappels | Créer, modifier, terminer, rouvrir et supprimer des rappels | ✅ |
| Détails | Modifier le titre et les notes, et ajouter une URL | ✅ |
| Drapeaux et priorité | Signaler ou retirer le drapeau et définir une priorité élevée, moyenne ou faible | ✅ |
| Photos | Prendre une photo, joindre des photos de la galerie et les supprimer | ✅ |
| Documents | Numériser un document directement dans un rappel | ❌ |
| Sous-tâches | Ajouter, modifier, développer et réduire des sous-tâches | ✅ |
| Sous-tâches | Glisser pour réorganiser, mettre en retrait sous un parent ou ramener au niveau supérieur | ✅ |
| Modification groupée | Définir les dates, heures, tags, drapeaux et priorités de plusieurs rappels | ✅ |
| Actions groupées | Déplacer les rappels sélectionnés vers une autre liste ou section, les marquer comme terminés ou les supprimer | ✅ |
| Terminés | Afficher, masquer et effacer les rappels terminés | ✅ |
| Supprimés récemment | Consulter les suppressions des 30 derniers jours, puis restaurer ou supprimer définitivement à l’unité ou en lot | ✅ |
| Widget d’écran d’accueil | Choisir une liste, afficher les rappels et les cocher depuis l’écran d’accueil | ✅ |
| Impression | Imprimer une liste et ses rappels | ✅ |

### Date, répétitions et lieu

| Type | Fonctionnalité | Pris en charge |
| --- | --- | :---: |
| Date et heure | Définir une date d’échéance, une heure précise ou un rappel sur toute la journée | ✅ |
| Fuseau horaire | Choisir un fuseau horaire lors de la configuration d’un rappel | ✅ |
| Rappels anticipés | Recevoir une notification quelques minutes, heures ou jours avant l’échéance | ✅ |
| Rappels urgents | Déclencher une alarme à l’échéance, puis la répéter, terminer ou ignorer | ✅ |
| Répétitions | Répéter toutes les heures, tous les jours, semaines, mois, ans, en semaine ou le week-end | ✅ |
| Répétitions personnalisées | Définir un intervalle, choisir les jours de la semaine et fixer une date de fin | ✅ |
| Répétitions personnalisées | Choisir des jours du mois, des mois de l’année ou une règle comme le dernier jour ouvrable du mois | ✅ |
| Lieu | Rechercher un lieu et définir des conditions d’arrivée, de départ, de montée ou de descente de voiture | ✅ |
| Lieu | Déclencher une notification sur Android à l’arrivée, au départ ou en montant/descendant de voiture | ❌ |
| En envoyant un message | Choisir un contact et recevoir un rappel en lui écrivant | ❌ |

Les alertes urgentes nécessitent les autorisations d’alarme et de notification d’Android. Reminders peut envoyer les conditions de lieu à iCloud. Si vous comptez sur les alertes d’arrivée ou de départ, vérifiez l’accès à la localisation et les réglages de Rappels sur votre appareil Apple.

### Listes, sections et modèles

| Type | Fonctionnalité | Pris en charge |
| --- | --- | :---: |
| Mes listes | Créer, renommer et supprimer des listes, et choisir couleurs et symboles | ✅ |
| Apparence | Choisir un emoji rapide ou saisir n’importe quel emoji du clavier comme icône de liste | ✅ |
| Mes listes | Glisser pour réorganiser les listes, les épingler et les désépingler | ✅ |
| Groupes | Créer, renommer et supprimer des groupes, ou glisser une liste sur une autre pour les regrouper | ✅ |
| Sections | Créer, renommer, réorganiser, supprimer, développer et réduire des sections | ✅ |
| Vues | Basculer entre la vue en liste et la vue en colonnes | ✅ |
| Tri | Glisser pour réorganiser ou trier par date d’échéance, date de création, priorité ou titre dans les deux sens | ✅ |
| Courses | Créer une liste de courses ou convertir une liste standard en liste de courses | ✅ |
| Catégories de courses | Classer automatiquement les articles et mémoriser les corrections manuelles | ✅ |
| Modèles | Enregistrer une liste comme modèle avec ou sans les éléments terminés | ✅ |
| Modèles | Créer une liste à partir d’un modèle, modifier et supprimer des modèles | ✅ |

### Recherche, tags et Listes intelligentes

| Type | Fonctionnalité | Pris en charge |
| --- | --- | :---: |
| Recherche | Rechercher dans les titres, notes, tags et URL sur toutes les listes ou dans une liste | ✅ |
| Recherche | Inclure ou masquer les rappels terminés dans les résultats | ✅ |
| Tags | Ajouter plusieurs tags, les renommer, les retirer d’un élément ou les supprimer | ✅ |
| Navigateur de tags | Parcourir tous les rappels tagués ou filtrer par tags sélectionnés | ✅ |
| Listes intelligentes intégrées | Aujourd’hui, À venir, Tous, Signalé, Urgent et Terminés | ✅ |
| Listes intelligentes intégrées | Regrouper les articles de toutes les listes de courses dans une seule liste intelligente Courses | ❌ |
| Aujourd’hui et À venir | Voir les éléments du jour et en retard dans Aujourd’hui et parcourir les rappels planifiés par date dans À venir | ✅ |
| Accueil | Afficher, masquer et réorganiser les listes intelligentes intégrées et les listes épinglées dans une grille uniforme à 2 colonnes | ✅ |
| Listes intelligentes personnalisées | Filtrer par tag, date, moment de la journée, lieu, drapeau, priorité et liste | ✅ |
| Filtres combinés | Correspondre à l’une ou à toutes les conditions, et inclure ou exclure certains tags et listes | ✅ |
| Filtres de date | Choisir une date, une plage, une période relative ou les rappels sans date | ✅ |
| Conversion de liste | Convertir une liste non par défaut et non partagée en liste intelligente, en déplaçant les rappels et en les taguant automatiquement | ✅ |

## Quelles modifications sont envoyées vers iCloud ?

Ce tableau couvre **Android → iCloud**. Par exemple, vous pouvez passer en vue colonnes ou enregistrer des modèles sur votre téléphone, mais cela reste local et ne se répercute pas sur votre Mac. ✅ signifie que l’envoi est implémenté. ❌ signifie qu’il est absent ou peu fiable. Ces entrées reflètent le code et certaines nécessitent encore des tests sur un véritable compte iCloud.

| Type | Fonctionnalité | Pris en charge |
| --- | --- | :---: |
| Rappels | Créer, modifier, terminer, rouvrir, supprimer et déplacer des rappels entre listes iCloud | ✅ |
| Détails | Titre, notes, tags, drapeaux, priorité et statut Urgent | ✅ |
| Pièces jointes | Ajouter, modifier ou supprimer une URL, et ajouter ou supprimer des images | ✅ |
| Dates et répétitions | Date d’échéance, heure, statut toute la journée, règles de répétition et date de fin | ✅ |
| Fuseau horaire | Définir, modifier ou effacer le fuseau horaire d’un rappel horaire et le synchroniser vers iCloud | ✅ |
| Rappels anticipés | Définir ou supprimer des rappels anticipés une fois que Reminders a lu l’identifiant de compte depuis une alerte existante | ✅ |
| Lieu | Enregistrer un lieu avec condition d’arrivée, de départ ou déclencheur voiture | ✅ |
| Sous-tâches | Créer et modifier des sous-tâches, changer le parent ou remonter une sous-tâche au niveau supérieur | ✅ |
| Listes | Créer, renommer, supprimer, épingler, désépingler et réorganiser les listes épinglées, et basculer entre liste standard et Courses | ✅ |
| Apparence | Couleurs prédéfinies, symboles pris en charge et icônes emoji (les icônes locales non mappées conservent l’icône cloud) | ✅ |
| Groupes | Créer, renommer et supprimer des groupes, et déplacer des listes standard entre groupes | ✅ |
| Sections | Créer, renommer, supprimer et réorganiser des sections, et déplacer des éléments entre sections | ✅ |
| Listes intelligentes | Créer, modifier et supprimer des listes intelligentes personnalisées, convertir des listes standard ou Courses en listes intelligentes, et mettre à jour filtres et tri | ✅ |
| Ordre | Réorganiser les listes existantes, changer les modes de tri et synchroniser l’ordre manuel des rappels ouverts, sous-tâches et nouveaux éléments | ✅ |
| Ordre | Conserver la position exacte dans la barre latérale des listes nouvellement créées | ❌ |
| Supprimés récemment | Restaurer et supprimer définitivement des rappels | ✅ |
| Modèles | Synchroniser et partager des modèles via iCloud | ❌ |
| Collaboration | Affiche les badges des listes partagées iCloud, mais ne permet pas d’inviter des collaborateurs, d’assigner des rappels ni de voir Assignés à moi | ❌ |

La vue en colonnes, les sections réduites et la visibilité des listes intelligentes intégrées restent sur votre téléphone, tandis que les listes épinglées et leur ordre se synchronisent avec iCloud. Une liste créée à partir d’un modèle peut se synchroniser avec iCloud, mais le modèle lui-même ne se synchronise pas.

## Comment connecter iCloud ?

1. Suivez les étapes de configuration lors de la première ouverture de l’application.
2. Vous pouvez aussi le configurer plus tard dans **Réglages → Rappels iCloud** en vous connectant avec votre compte Apple. La connexion s’effectue directement avec les serveurs d’Apple via SRP (votre mot de passe n’est jamais transmis en clair), et les identifiants de session restent chiffrés sur votre appareil sans passer par aucun serveur tiers. Une fois la vérification terminée, vos listes et rappels iCloud apparaissent rapidement.
3. Choisissez **Bidirectionnelle**, **Téléchargement uniquement** ou **Envoi uniquement**.

Si vous avez déjà des listes locales importantes avant de vous connecter, exportez une sauvegarde dans **Réglages → Synchronisation entre appareils → Sauvegarde et restauration** et choisissez **Fusionner avec les rappels locaux** (les listes locales préexistantes ne sont pas envoyées automatiquement ; vous pouvez les migrer à tout moment depuis la page de synchronisation).

Les modifications effectuées hors ligne sont conservées sur votre appareil et relancées dès la reconnexion. Les modifications et nouvelles listes créées lorsque la synchronisation est désactivée ou en mode **Téléchargement uniquement** sont également mises en file d’attente localement pour votre compte et envoyées automatiquement dès que vous réactivez la synchronisation ou repassez en mode **Bidirectionnelle** ou **Envoi uniquement**. Consultez **Modifications en attente et échouées** pour suivre les éléments restants ou en erreur.

**Remarque :** Déplacer un rappel iCloud vers une liste purement locale peut supprimer l’original d’iCloud. Pour garder une copie locale, laissez l’original en place et créez un nouveau rappel dans la liste locale.

[Problèmes de synchronisation connus et plan de correction (中文)](../icloud-reminders-upload-plan.zh-CN.md)

<details>
<summary>Guides officiels d’Apple</summary>

- [Détails des rappels](https://support.apple.com/fr-fr/guide/iphone/iphec7a1de82/ios) · [Dates et répétitions](https://support.apple.com/fr-fr/guide/reminders/remnd4b206fb/mac) · [Alertes de lieu et voiture](https://support.apple.com/fr-fr/guide/reminders/remndc729e28/mac) · [Achèvement et widgets](https://support.apple.com/fr-fr/guide/iphone/iph3fb74d597/ios) · [Supprimés récemment](https://support.apple.com/fr-fr/guide/iphone/iph51b488c05/ios)
- [Listes et groupes](https://support.apple.com/fr-fr/guide/iphone/iph2c6cf708e/ios) · [Modifications groupées, sections et tri](https://support.apple.com/fr-fr/guide/iphone/iph82596cb20/ios) · [Listes de courses](https://support.apple.com/fr-fr/guide/iphone/iph80ba26e1f/ios) · [Modèles](https://support.apple.com/fr-fr/guide/iphone/iph3735c6147/ios) · [Impression](https://support.apple.com/fr-fr/guide/iphone/iph46445b490/ios)
- [Recherche](https://support.apple.com/fr-fr/guide/iphone/iphd82e33605/ios) · [Tags et icônes](https://support.apple.com/fr-fr/119953) · [Listes intelligentes](https://support.apple.com/fr-fr/guide/iphone/iphe882772ed/ios) · [Partage et attributions](https://support.apple.com/fr-fr/guide/iphone/iph2a8f9121e/ios)

</details>

## Compiler depuis les sources

Reminders fonctionne sous Android 10 ou version ultérieure sur les appareils ARM64 et x86_64. Installez JDK 21, Android SDK 37, NDK 27.1.12297006, CMake 3.22.1 et Rust stable. Définissez `ANDROID_HOME` et exécutez ces commandes depuis la racine du dépôt.

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.1.12297006"
rustup target add aarch64-linux-android x86_64-linux-android
cargo install cargo-ndk --locked
./gradlew :todo:assembleDebug :wear:assembleDebug
```

- [Android](../../todo/) · `todo/build/outputs/apk/debug/todo-debug.apk`
- [Wear OS](../../wear/) · `wear/build/outputs/apk/debug/wear-debug.apk`

## Crédits

L’[application Android](../../todo/) utilise Kotlin, Jetpack Compose et [Glasmio](../glasmio.md). Le [moteur de synchronisation iCloud](../../rust/crates/quince-mobile/README.md) est basé sur [Skykeep](https://github.com/YashwanthKamireddi/Skykeep). Reminders est une application tierce indépendante qui se connecte à iCloud via les [points de terminaison web privés d’Apple](../../rust/crates/quince-icloud/README.md). Toute modification de ces points de terminaison peut affecter la synchronisation.

[Licence du dépôt (GPL-3.0)](../../LICENSE) · [Licence Glasmio (Apache-2.0)](../../licenses/Apache-2.0.txt) · [Mentions tierces](../../THIRD_PARTY_NOTICES.md)
