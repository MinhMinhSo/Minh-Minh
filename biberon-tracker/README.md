# Biberons Bébé

Application Android (Kotlin) pour suivre les biberons de votre bébé : historique des prises, import/export CSV et rappel paramétrable qui se déclenche après un délai suivant le **dernier biberon enregistré**.

## Fonctionnalités

- **Suivi des biberons** : bouton `+` pour enregistrer une prise (quantité en ml, date et heure ajustables), appui long sur une ligne pour supprimer.
- **Import CSV initial** : menu `Importer un CSV` pour charger un historique existant.
- **Export CSV** : menu `Exporter en CSV` (format réimportable).
- **Rappel paramétrable** : menu `Régler le rappel`, délai en heures/minutes après la dernière prise. Une notification « C'est l'heure du biberon » est affichée ; si aucune nouvelle prise n'est enregistrée, le rappel se répète à chaque intervalle. Mis à 0 h 00, le rappel est désactivé.
- Le rappel est reprogrammé automatiquement après chaque prise, suppression ou redémarrage du téléphone.

## Format CSV accepté

Une ligne par prise, avec la date en premier champ, la quantité en ml en second champ (optionnelle) et une note en troisième champ (optionnelle). Séparateur `,` ou `;`, première ligne d'en-tête ignorée automatiquement. Exemples de lignes valides :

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
