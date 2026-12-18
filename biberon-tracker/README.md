# Biberons Bébé

Application Android (Kotlin) pour suivre les biberons de votre bébé : historique des prises, import/export CSV et rappel paramétrable qui se déclenche après un délai suivant le **dernier biberon enregistré**.

## Fonctionnalités

- **Suivi des prises par type** : lait artificiel, lait maternel, tirage de lait, couche — boutons ronds rapides en haut de l'écran (un appui), bouton `+`, ou widget d'accueil.
- **Historique groupé par jour** : en-tête de journée avec résumé (volumes et nombre de prises par type), comme Baby Tracker ; appui long sur une entrée pour supprimer.
- **Graphiques** : menu `Graphiques` — filtres par type (Tous / 🍼 / 🤱 / 💧 / 🧷), période Semaine ou Mois, barres empilées jour par jour, statistiques **moy / min / max** et période affichée.
- **Comptes & partage** : menu `Compte & partage` — connexion par e-mail (Firebase Auth) et **code de partage familial** : l'autre parent installe l'app, crée son compte, saisit le code, et voit/saisit les mêmes données (synchronisation Firestore automatique). Fonctionne aussi hors-ligne : tout est stocké localement puis synchronisé à la reconnexion.
- **Import CSV initial** : menu `Importer un CSV`, puis choix du type correspondant au fichier (lait artificiel, lait maternel, tirages ou couches).
- **Widget d'accueil** : dernier biberon affiché + 3 boutons (artificiel, maternel, tiré) qui ouvrent la saisie rapide avec le type pré-sélectionné.
- **Export CSV** : menu `Exporter en CSV` (format réimportable).
- **Rappel paramétrable** : menu `Régler le rappel`, délai en heures/minutes après la dernière prise (biberon au sein ou artificiel). Notification « C'est l'heure du biberon » ; répétition tant qu'aucune nouvelle prise n'est enregistrée. Mis à 0 h 00, le rappel est désactivé.
- Interface inspirée de Baby Tracker (en-tête dégradé pastel, boutons ronds, cartes arrondies).

## Configuration de la synchronisation (comptes partagés)

L'app compile et fonctionne sans compte ; pour activer le partage entre plusieurs personnes :

1. Créez un projet gratuit sur [console.firebase.google.com](https://console.firebase.google.com) (Analytics optionnel).
2. Ajoutez une application Android avec le paquet `com.minhminhso.biberon`, puis copiez les valeurs **apiKey**, **projectId** et **appId** (bouton SDK setup / contenu du google-services.json).
3. Renseignez-les dans `biberon-tracker/gradle.properties` :
   ```
   firebaseApiKey=AIza...
   firebaseProjectId=mon-projet
   firebaseAppId=1:123456789:android:abcdef
   ```
4. Activez **Authentication → Sign-in method → Email/Password**, puis créez **Firestore Database** (mode production). Règles minimales (à adapter) :
   ```
   rules_version = '2';
   service cloud.firestore {
     match /databases/{database}/documents {
       match /families/{code}/{document=**} {
         allow read, write: if request.auth != null;
       }
       match /users/{uid} {
         allow read, write: if request.auth != null && request.auth.uid == uid;
       }
     }
   }
   ```
5. Poussez les changements : la CI recompile un APK avec la configuration, et le menu `Compte & partage` devient actif sur les deux téléphones.

## Format CSV / Excel accepté

L'import accepte les fichiers **.csv**, **.xlsx** et **.xls** (première feuille du classeur). Une ligne par prise, avec la date en première colonne, la quantité en ml en deuxième colonne (optionnelle) et une note en troisième colonne (optionnelle). Séparateur `,` ou `;`, première ligne d'en-tête ignorée automatiquement.

Formats reconnus pour la date : cellules date Excel natives, numéros de série Excel (1954–2119), `yyyy-MM-dd HH:mm[:ss]`, `yyyy-MM-ddTHH:mm[:ss]`, `dd/MM/yyyy HH:mm[:ss]`, `dd/MM/yy HH:mm`, `d/M/yyyy HH:mm` et timestamps Unix (secondes ou millisecondes). Exemples de lignes valides :

```
2024-01-15 08:30,120
2024-01-15T11:45:00,150,Rots
15/01/2024 14:20;90;Bon appétit
1705306200,120
```

Formats de date reconnus : `yyyy-MM-dd HH:mm[:ss]`, `yyyy-MM-ddTHH:mm[:ss]`, `dd/MM/yyyy HH:mm[:ss]`, `dd/MM/yy HH:mm`, `d/M/yyyy HH:mm` et timestamps Unix (secondes ou millisecondes).

## Compilation

Ouvrir le dossier `biberon-tracker` dans Android Studio (Koala ou plus récent, SDK Android 34), puis Run. En ligne de commande : `gradle wrapper` une fois, puis `./gradlew :app:assembleDebug`.

## Permissions

- `POST_NOTIFICATIONS` : afficher le rappel (Android 13+).
- `SCHEDULE_EXACT_ALARM` : précision de l'alarme (Android 12+). Sans cette autorisation, le rappel reste actif mais peut être décalé de quelques minutes ; l'application propose d'ouvrir les réglages.
- `RECEIVE_BOOT_COMPLETED` : reprogrammer le rappel après redémarrage.

Aucune donnée ne quitte le téléphone : tout est stocké localement (base Room `biberon.db`).
