# Examen DevSecOps : API Bibliothèque

API REST Spring Boot 3 (Java 17) de gestion de livres, livrée par un pipeline CI/CD DevSecOps complet :
Gitleaks → Build/Tests Maven → SonarCloud → Docker → Trivy → Docker Hub, plus du monitoring Prometheus/Grafana.

## L'application

| Méthode | URL | Description | Accès |
|---|---|---|---|
| GET | `/` | Message d'accueil | public |
| GET | `/api/livres` | Liste des livres | public |
| GET | `/api/livres/{id}` | Un livre (404 s'il n'existe pas) | public |
| POST | `/api/livres` | Ajouter un livre (JSON validé, 400 si invalide) | **ADMIN** |
| DELETE | `/api/livres/{id}` | Supprimer un livre | **ADMIN** |
| POST | `/api/livres/{id}/emprunter` | Emprunter (409 si déjà emprunté) | USER ou ADMIN |
| POST | `/api/livres/{id}/rendre` | Rendre (409 si déjà disponible) | USER ou ADMIN |
| GET | `/actuator/health` | Santé (health check Docker) | public |
| GET | `/actuator/prometheus` | Métriques | MONITORING ou ADMIN |
| * | toute autre URL | | refusée |

Exemple (ajout d'un livre en tant qu'admin) :
```powershell
curl.exe -u "admin:$env:APP_ADMIN_PASSWORD" -X POST http://localhost:8080/api/livres -H "Content-Type: application/json" -d '{\"titre\":\"Candide\",\"auteur\":\"Voltaire\",\"annee\":1759}'
```

## Sécurité applicative (OWASP A01 et A07)

Cette partie est implémentée avec Spring Security, dans `src/main/java/.../security/`.

| Mesure | Détail | Risque OWASP couvert |
|---|---|---|
| Contrôle d'accès par rôle | `GET` public. `POST` et `DELETE` réservés à `ADMIN`. Emprunter et rendre réservés à `USER` ou `ADMIN`. Toute autre URL refusée (*deny by default*) | A01 Broken Access Control |
| Actuator protégé | Seul `/health` est public. `/prometheus` exige le compte `MONITORING`, le reste exige `ADMIN` | A01, A05 |
| Authentification HTTP Basic sans état | Pas de session ni de cookie, donc pas de risque CSRF (CSRF désactivé volontairement) | A07 |
| Mots de passe hors du code | Ils sont lus depuis les variables d'environnement `APP_*_PASSWORD` et hashés en BCrypt en mémoire | A07, A02 |
| Fail fast | L'app **refuse de démarrer** si un mot de passe manque ou fait moins de 12 caractères | A07 |
| Pas de fuite d'information | Pas de stacktrace ni de message d'erreur dans les réponses, et les mots de passe sont masqués dans les logs | A05 |
| En-têtes HTTP | `Content-Security-Policy`, `X-Frame-Options: DENY`, `Strict-Transport-Security` (en HTTPS), `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `Cache-Control: no-store` | A05 |

Les comptes :

| Compte | Rôle | Variable du mot de passe | Variable du nom (optionnelle) |
|---|---|---|---|
| `admin` | ADMIN | `APP_ADMIN_PASSWORD` | `APP_ADMIN_USERNAME` |
| `lecteur` | USER | `APP_USER_PASSWORD` | `APP_USER_USERNAME` |
| `prometheus` | MONITORING | `APP_MONITORING_PASSWORD` | `APP_MONITORING_USERNAME` |

Ces mesures sont vérifiées par des tests :
- `SecurityTest` vérifie le 401 sans authentification ou avec de mauvais identifiants, le 403 sans les droits, le 200 ou 201 avec les droits, et la présence des en-têtes.
- `SecurityUsersPropertiesTest` vérifie que l'app refuse de démarrer sans mot de passe ou avec un mot de passe trop court.
- Les mots de passe des tests sont générés aléatoirement à chaque exécution : **aucun secret n'est dans le dépôt**.
- Le pipeline CI rejoue les mêmes contrôles (401, 403, 201) sur le conteneur Docker réel.

---

## Étape 1 : créer l'app et la lancer en local

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
mvn clean package
```
Les mots de passe sont obligatoires (12 caractères minimum). Pour en générer des aléatoires dans la session PowerShell :
```powershell
$env:APP_ADMIN_PASSWORD = [guid]::NewGuid().ToString(); $env:APP_USER_PASSWORD = [guid]::NewGuid().ToString(); $env:APP_MONITORING_PASSWORD = [guid]::NewGuid().ToString()
```
```powershell
java -jar target/bibliotheque.jar
```
Ouvrir http://localhost:8080 puis http://localhost:8080/api/livres

## Étape 2 : image Docker

```powershell
docker build -t bibliotheque .
```
```powershell
docker run -d --name bibliotheque -p 8080:8080 -e APP_ADMIN_PASSWORD -e APP_USER_PASSWORD -e APP_MONITORING_PASSWORD bibliotheque
```
`-e NOM` sans valeur transmet la variable de la session au conteneur : les mots de passe n'apparaissent ni dans la commande ni dans l'historique.
Le Dockerfile utilise une image JRE Alpine légère, met à jour les paquets (moins de CVE), lance l'app avec un **utilisateur non-root** et déclare un **HEALTHCHECK**.

## Étape 3 : dépôt GitHub

1. Créer un dépôt vide sur GitHub, par exemple `examen-devsecops`.
2. Dans le dossier `examen` :
```powershell
git init
git add .
git commit -m "feat: create bibliotheque app"
git branch -M main
git remote add origin https://github.com/<utilisateur>/examen-devsecops.git
git push -u origin main
```

## Étape 4 : secrets GitHub

Dans *Settings → Secrets and variables → Actions*, ajouter :

| Secret | Valeur |
|---|---|
| `DOCKERHUB_USERNAME` | ton identifiant Docker Hub |
| `DOCKERHUB_TOKEN` | un *Access Token* Docker Hub (Account settings → Personal access tokens) |
| `SONAR_TOKEN` | token SonarCloud (My Account → Security) |
| `SONAR_ORGANIZATION` | clé de l'organisation SonarCloud |
| `SONAR_PROJECT_KEY` | clé du projet SonarCloud |

Côté SonarCloud : importer le dépôt, puis dans *Administration → Analysis Method* **désactiver "Automatic Analysis"**, sinon l'analyse lancée par le CI échoue.

## Étape 5 : pipeline CI/CD (`.github/workflows/ci.yml`)

À chaque push sur `main`, le pipeline exécute :

1. **Checkout** avec l'historique complet
2. **Gitleaks** : détection de secrets dans le code et l'historique (rapport `gitleaks-report`)
3. **JDK 17**, puis **compilation**
4. **`mvn verify`** : tests unitaires (JUnit + MockMvc) et couverture JaCoCo (rapport `test-reports`)
5. **SonarCloud** : analyse SAST, qualité du code et couverture
6. **Build Docker**
7. **Test du conteneur** avec des mots de passe aléatoires générés pour le run : health check, puis contrôles d'accès (200 public, 401 sans authentification, 403 pour USER, 201 pour ADMIN, métriques protégées). Le pipeline échoue si un contrôle ne donne pas le code attendu.
8. **Trivy** : scan des CVE CRITICAL/HIGH de l'image (rapport `trivy-report` + tableau dans les logs)
9. **Push** sur Docker Hub (seulement sur push, pas sur pull request)

Les rapports se téléchargent dans l'onglet *Actions → run → Artifacts*.

### Démonstration Gitleaks (comme au TP)
Créer une branche, ajouter un faux secret dans un fichier (par exemple une fausse clé AWS `AKIA...`), pousser : le job Gitleaks échoue. Supprimer ensuite le fichier et la branche.
Attention : si le faux secret est poussé sur `main`, il reste dans l'historique et Gitleaks bloquera tous les runs suivants.

## Étape 6 : corriger les vulnérabilités

Lire le rapport Trivy et le tableau dans les logs. Pour corriger :
- monter la version de Spring Boot dans `pom.xml` (dépendances Java)
- changer ou mettre à jour l'image de base dans le `Dockerfile` (paquets OS)

Committer avec un message du type `fix: vulnerabilities`, puis vérifier le nouveau rapport.

## Étape 7 : monitoring Prometheus + Grafana

1. Créer `monitoring/.env` à partir de `monitoring/.env.example` et y mettre des mots de passe d'au moins 12 caractères. Ce fichier est ignoré par git.
2. Lancer :
```powershell
mvn clean package
```
```powershell
cd monitoring
```
```powershell
docker compose up -d --build
```

| Service | URL |
|---|---|
| Application | http://localhost:8080 |
| Prometheus | http://localhost:9090 (Status → Targets : `bibliotheque` doit être **UP**) |
| Grafana | http://localhost:3001 (utilisateur `admin`, mot de passe `GRAFANA_ADMIN_PASSWORD` du `.env`) |

`/actuator/prometheus` est protégé. Prometheus s'authentifie avec le compte `prometheus` (`basic_auth` dans `prometheus.yml`). Son mot de passe lui est transmis par un **secret Docker** monté dans `/run/secrets/`, créé à partir de `APP_MONITORING_PASSWORD` : il n'est donc écrit dans aucun fichier versionné.

La source de données Prometheus est déjà configurée dans Grafana (`monitoring/grafana/datasource.yml`).
Pour un dashboard : *Dashboards → New → Import* avec l'ID **4701** (JVM Micrometer) ou **11378** (Spring Boot), ou des requêtes à la main :
- `http_server_requests_seconds_count{application="bibliotheque"}`
- `jvm_memory_used_bytes{application="bibliotheque"}`
- `process_cpu_usage`

Générer un peu de trafic pour voir les courbes bouger :
```powershell
1..50 | ForEach-Object { curl.exe -s http://localhost:8080/api/livres > $null }
```

Arrêter :
```powershell
docker compose down
```

## Structure

```
examen/
├── .github/workflows/ci.yml      pipeline DevSecOps
├── Dockerfile                    image sécurisée (non-root, healthcheck)
├── pom.xml                       Spring Boot 3.3, Java 17, JaCoCo
├── monitoring/                   Prometheus + Grafana + app
└── src/
    ├── main/java/com/examen/bibliotheque/
    │   ├── controller/           AccueilController, LivreController
    │   ├── model/Livre.java
    │   ├── security/             SecurityConfig, SecurityUsersProperties
    │   └── service/LivreService.java
    └── test/java/...             tests unitaires, d'intégration et de sécurité
```
