# Widget Android — Mon Carnet Routier

## Règle de sécurité du projet

Ce travail est isolé sur la branche `feature/widget-android-current`, créée depuis `android-play-build`.
Ne jamais modifier ni fusionner automatiquement vers `main`. Ne jamais remplacer la version actuellement distribuée sur Google Play sans accord explicite du propriétaire.

## Objectif fonctionnel

Créer un véritable widget Android redimensionnable, au style bleu nuit cohérent avec l'application, affichant les données du jour :
- heures de conduite ;
- heures de travail ;
- total des heures ;
- kilomètres du jour ;
- raccourci ouvrant Mon Carnet Routier.

Les valeurs doivent provenir des données du compte connecté et être séparées par utilisateur.

## État technique constaté

- L'application web est une PWA, empaquetée en TWA avec Bubblewrap.
- Le dépôt ne contient pas actuellement de projet Android natif persistant : le workflow génère le projet dans le runner avec `bubblewrap update`.
- Les données du carnet sont conservées dans le stockage local du navigateur et synchronisées avec Supabase dans la table `carnet_utilisateur`, protégée par l'identifiant utilisateur.
- La session Google/Supabase est gérée dans le contexte web de la TWA. Un widget Android natif ne peut pas lire directement le stockage local du navigateur ni réutiliser automatiquement cette session.
- Le workflow de compilation attend les secrets de signature déjà configurés dans GitHub Actions. Ne jamais afficher, déplacer ou remplacer la clé privée.

## Architecture à valider avant le code du widget

1. Conserver intégralement le site web, son service worker, les données locales et les fonctions de sauvegarde/restauration.
2. Ajouter un projet Android natif durable et un `AppWidgetProvider` au paquet existant `fr.nounours79.moncarnetroutier`.
3. Définir un mécanisme d'échange de données sécurisé entre l'application et le widget. Ne jamais embarquer une clé Supabase service-role ni un mot de passe dans l'application.
4. Garantir l'isolation des données par compte et un état explicite lorsque le widget ne peut pas actualiser les données.
5. Adapter la compilation Android pour inclure le code natif sans que `bubblewrap update` l'efface.
6. Compiler et tester l'APK/AAB sur une branche dédiée. Vérifier la continuité du package et de la signature avant toute publication.
7. N'intégrer aucune modification à `main` et ne publier aucune mise à jour Play Store sans autorisation explicite.

## Avancement du 18/12/2026

- Branche de travail actuelle : `feature/widget-android-current`, créée depuis `main` pour conserver la version web actuelle.
- La page `widget-connect.html` et son accès depuis la section Sauvegarde sont préparés sur cette branche.
- Le code natif du widget, le stockage chiffré du jeton dans Android Keystore et le script de greffe après génération Bubblewrap sont ajoutés.
- Le service Edge Function et le SQL des deux tables de jetons sont écrits, mais **pas déployés et pas exécutés** dans Supabase.
- La compilation Android de test a commencé sur cette branche. Elle ne publie rien sur Google Play.
- Version Android réservée à cette future compilation : 1.0.2, code 3.
- La branche `main`, la sauvegarde existante, le service de connexion et la version Play actuelle n'ont pas été modifiés.

## Blocage à résoudre

Le widget ne doit pas afficher des valeurs factices ni des données d'un autre compte. Le point préalable est donc de concevoir et tester le pont sécurisé entre la session Supabase du navigateur et le composant Android natif. Tant que ce pont n'est pas validé, il ne faut pas générer ni publier un widget prétendant afficher les vraies heures du carnet.
