# BIR — Signature Android permanente

Le dépôt de référence est `Delor85/BlueAuto`. La clé originale se nomme `BlueMagic-permanent-release.keystore`. Le propriétaire conserve la référence dans sa Bibliothèque ChatGPT, sous `/Blue Magic/Signature permanente/`.

- Conserver le paquet `com.profitloop.blueauto` et augmenter le versionCode pour chaque mise à jour.
- Réserver les secrets GitHub Actions `BLUE_MAGIC_ANDROID_KEYSTORE_BASE64` et `BLUE_MAGIC_ANDROID_KEYSTORE_PASSWORD` aux opérations de signature autorisées. Ne jamais les modifier ou les remplacer sans autorisation du propriétaire.
- Ne jamais publier ou journaliser une clé privée, son encodage ou un mot de passe. Exclure également les secrets des rapports, pièces jointes, caches et diagnostics. Détruire les fichiers temporaires de signature même en cas d’échec.
- Vérifier la signature Android de chaque APK avec apksigner et comparer le certificat avec une ancienne APK permanente. L’empreinte SHA-256 publique de référence est `f51e1d84271d3c4e229ce3cb424b36c8d564832b939e496bfc50352339b769b5`.
- Suspendre la livraison si la clé manque ou si le certificat diffère. En cas de divergence, privilégier la référence privée de la Bibliothèque après vérification. Ne jamais créer de clé de remplacement sans autorisation explicite.
- Contrôler la mise à jour sur une ancienne version avec conservation des données. Distinguer la compatibilité de signature, l’installation, la mise à jour, la validation en émulateur et la validation sur un téléphone Camtel.
- Livrer uniquement une APK permanente dont le certificat, la version et l’empreinte du fichier ont été vérifiés.
