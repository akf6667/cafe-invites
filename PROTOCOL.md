# Cecotec Cremmaet Compactccino Connected – protocole (rétro-ingénierie APK 1.1.1, Flutter / Dart 2.16.2)

## HTTP (BladeX)
- Base : https://product.kitchenidea.org/api/
- En-têtes : `Authorization: Basic c3dvcmQ6c3dvcmRfc2VjcmV0` (sword:sword_secret), `blade-auth: bearer <access_token>`,
  `User-Type: android`, `Cloud-Kit-App-Language`, `Cloud-Kit-App-Type`, `Cloud-Kit-Cur-App-Version`, `Cloud-Kit-Cur-Device-Sn`
- Login : POST blade-auth/oauth/token (form-urlencoded) : grant_type=password, username, password (chiffré RSA, clé publique ci-dessous, base64),
  email, nickName, msgToken, loginType=0, languageCode, appType=2
- Infos MQTT : GET blade-baseservice/serviceConfig/snailWaiting?protocol=0&serviceType=0
  -> data : serviceList (= hôte), servicePort, snail (= user, base64), waiting (= mot de passe, base64), requesterUuid, encryptionType
- Appareils : GET blade-device/device/deviceBaseInfo (champs sn / deviceSn / modleCode / productType / isOnline)
- En ligne ? : blade-device/deviceRunning/isDeviceOnline (sourceType=1, sn)

## MQTT (mqtt_client, MQTT 3.1.1)
- clientId = userId ; authenticateAs(snail, waiting)
- Publication (app -> machine) : `kitchenidea/U/D/<sn>`
- Abonnements : `kitchenidea/+/U/<…>`, `kitchenidea/<…>/+/U/<…>` (modèle C01/C0102), `kitchenidea/D/P/<…>`

## Trame (KIBuffer.DoPacket)
`55 01 01 10 LL LL FK TT NN NN <data UTF-8> TS TS TS TS CS`
- LL LL = (index fin des données − 6), big-endian (2 octets)
- FK = funkey ; TT = type de donnée (0x16 = JSON) ; NN NN = longueur des données
- TS = horodatage Unix en secondes (4 octets BE) ; CS = somme de tous les octets précédents & 0xFF

## Funkeys café (JSON compact, clés dans l'ordre)
- 59 Préparer : {"type":1,"subtype":0,"recipeType":"9","recipeId":"<102..131>","op":0}
- 48 Contrôle : {"type":1,"subtype":0,"operate":X} — 0 = démarrer (bouton ▶ de l'écran), 2 = arrêter
- Séquence d'une boisson : 59 (ouvre l'écran de la boisson) → [56 réglages] → 48 operate 0
- 52 Changement de paramètres : {"type":1,"menu":..,"param":..,"volume":..}
- 56 Réglage : {"type":1,"subType":0,"cPowder":"g","cVolume":"ml","water":"ml","temp":"°C","time":"s mousse"} — valeurs en TEXTE, "0" si absent
- 62 Étapes : {"type":1,"subtype":0,"stepSrc":..,"stepDest":..,"op":..}
- 50 Alerte de page : {"type":1,"page":..,"menu":..,"dialog":..,"op":..}
- 31 Demande d'état complet : {}
- Réception : clés errorType, rawMainData, funkey, sysType

## Boissons (recipeId)
102 Américain, 103 Espresso, 104 Cappuccino, 105 Latte, 106 Lait, 107 Eau chaude, 108 Ristretto, 109 Lungo,
110 Café au lait, 111 Latte macchiato, 112 Café thermo, 113 Flat white, 114 Irish coffee, 115 Cremmaet, 116 Affogato,
117 Café viennois, 118 Chocolat au lait, 119 Moka, 120 Cherry Lady, 121 Café chocolat blanc, 122 Espresso vanille,
123 Banana Split, 124 White Lady, 125 Bombón, 126–131 boissons glacées (Ice Espresso, Ice Americano, Ice Cappuccino, Ice Latte, Ice Espresso Macchiato, Iced Frappé)

## Alertes machine
A01 porte ouverte, A02 réservoir d'eau absent, A03 manque d'eau, A04 bac à marc absent, A05 bac à marc plein,
A06 groupe café absent, A07 manque de grains, A08 conduit bouché, A09–A19 pannes techniques.
Pas de capteur de lait → estimation par l'appli.

## Clé publique RSA (mot de passe)
MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDLO8Q53Z2dlSse9AC/EQSDvihR… (texte complet dans blut/pp.txt, entrée pp+0x29410)

## Vérifié sur la machine (13/12/2026)
- Serveur MQTT : emqx.cecotecapps.net:1883 ; publication kitchenidea/U/D/<sn> ; la machine répond sur kitchenidea/D/P/<sn>
- SN = Base64 du 2e champ du QR code « Connecter l'application » (C01&<base64>…&uuid=…)
- 402 « 账号在其他地方登录 » = compte connecté ailleurs (une seule session par compte)
