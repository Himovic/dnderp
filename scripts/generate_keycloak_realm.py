#!/usr/bin/env python3
"""Generate deploy/keycloak/dd-erp-realm.json (realm, clients, Annexe G roles, demo users).

Keycloak only authenticates users (OIDC, SSO, MFA). Fine-grained authorisation (permissions,
scopes, SoD) is managed by the ERP platform module; realm roles below are the Annexe G
role catalogue used to bootstrap ERP role assignments.

Demo users share the password DEMO_PASSWORD and must never exist in production.
"""
import json, pathlib, sys

DEMO_PASSWORD = "DemoErp2026!"

# code, French label, Arabic label, English label, demo username, first name, last name
ROLES = [
    ("ERP_ADMIN", "Administrateur ERP", "مسؤول نظام ERP", "ERP administrator", "admin", "Karim", "Admin"),
    ("SECURITY_ADMIN", "Administrateur sécurité", "مسؤول الأمن", "Security administrator", "secadmin", "Samia", "Securite"),
    ("KEY_USER_FINANCE", "Key User Finance", "مستخدم رئيسي - المالية", "Finance key user", "ku-finance", "Farid", "Finance"),
    ("KEY_USER_PURCHASING", "Key User Achats", "مستخدم رئيسي - المشتريات", "Purchasing key user", "ku-achats", "Nadia", "Achats"),
    ("KEY_USER_SALES", "Key User Commercial", "مستخدم رئيسي - التجارة", "Sales key user", "ku-commercial", "Yacine", "Commercial"),
    ("KEY_USER_INVENTORY", "Key User Stocks", "مستخدم رئيسي - المخزون", "Inventory key user", "ku-stocks", "Lamia", "Stocks"),
    ("KEY_USER_WAREHOUSE", "Key User Entrepôt", "مستخدم رئيسي - المستودع", "Warehouse key user", "ku-entrepot", "Rachid", "Entrepot"),
    ("KEY_USER_PRODUCTION", "Key User Production", "مستخدم رئيسي - الإنتاج", "Production key user", "ku-production", "Hakim", "Production"),
    ("KEY_USER_QUALITY", "Key User Qualité", "مستخدم رئيسي - الجودة", "Quality key user", "ku-qualite", "Meriem", "Qualite"),
    ("KEY_USER_MAINTENANCE", "Key User Maintenance", "مستخدم رئيسي - الصيانة", "Maintenance key user", "ku-maintenance", "Sofiane", "Maintenance"),
    ("KEY_USER_HR", "Key User RH", "مستخدم رئيسي - الموارد البشرية", "HR key user", "ku-rh", "Amel", "Rh"),
    ("MANAGEMENT_CONTROLLER", "Contrôleur de gestion", "مراقب التسيير", "Management controller", "cdg", "Walid", "Controle"),
    ("TREASURER", "Trésorier", "أمين الخزينة", "Treasurer", "tresorier", "Karima", "Tresor"),
    ("ACCOUNTANT", "Comptable", "محاسب", "Accountant", "comptable", "Amina", "Comptable"),
    ("BUYER", "Acheteur", "مشتري", "Buyer", "acheteur", "Mourad", "Acheteur"),
    ("SALES_REP", "Commercial", "مندوب مبيعات", "Sales representative", "commercial", "Ilyes", "Vente"),
    ("STOREKEEPER", "Magasinier", "أمين المخزن", "Storekeeper", "magasinier", "Omar", "Magasin"),
    ("WAREHOUSE_TEAM_LEAD", "Chef d'équipe entrepôt", "رئيس فريق المستودع", "Warehouse team lead", "chef-entrepot", "Bilal", "Equipe"),
    ("PRODUCTION_PLANNER", "Planificateur production", "مخطط الإنتاج", "Production planner", "planificateur", "Nabil", "Planning"),
    ("QUALITY_MANAGER", "Responsable qualité", "مسؤول الجودة", "Quality manager", "resp-qualite", "Souad", "Qualite"),
    ("MAINTENANCE_TECHNICIAN", "Technicien maintenance", "تقني صيانة", "Maintenance technician", "technicien", "Adel", "Technicien"),
    ("HR_MANAGER", "Manager RH", "مدير الموارد البشرية", "HR manager", "manager-rh", "Leila", "Ressources"),
    ("EXECUTIVE", "Direction", "الإدارة العامة", "Executive management", "direction", "Mohamed", "Direction"),
    ("SUPPLIER_PORTAL", "Fournisseur (portail)", "مورد (البوابة)", "Supplier (portal)", None, None, None),
    ("CUSTOMER_PORTAL", "Client (portail)", "زبون (البوابة)", "Customer (portal)", None, None, None),
    ("PRODUCTION_LEAD", "Chef d'atelier", "رئيس الورشة", "Workshop lead", "chef-atelier", "Rachid", "Atelier"),
    ("QUALITY_TECHNICIAN", "Technicien contrôle qualité", "تقني مراقبة الجودة", "Quality control technician",
     "technicien-cq", "Lina", "Labo"),
    ("MAINTENANCE_MANAGER", "Responsable maintenance", "مسؤول الصيانة", "Maintenance manager", "resp-maintenance",
     "Mourad", "Maintenance"),
    ("PAYROLL_OFFICER", "Gestionnaire paie", "مسير الأجور", "Payroll officer", "gest-paie", "Sabrina", "Paie"),
    ("EMPLOYEE", "Collaborateur (libre-service)", "موظف (خدمة ذاتية)", "Employee (self-service)", "salarie", "Yacine",
     "Salarié"),
    ("AUDITOR", "Auditeur (lecture seule globale)", "مدقق (قراءة فقط)", "Auditor (global read-only)", "auditeur", "Djamel", "Audit"),
]

# Second users for the two-person rules of the demonstrations (validation ≠ preparation, double signature)
EXTRA_USERS = [
    ("SUPPLIER_PORTAL", "fournisseur-emb", "Salim", "Emballages"),
    ("CUSTOMER_PORTAL", "client-gros", "Yacine", "Grossiste"),
    ("ACCOUNTANT", "chef-comptable", "Rania", "ChefComptable"),
    ("KEY_USER_FINANCE", "daf", "Kamel", "Daf"),
]

WEB_REDIRECTS = ["http://localhost:4200/*", "http://localhost:8081/*"]
WEB_ORIGINS = ["http://localhost:4200", "http://localhost:8081"]


def realm():
    roles = [{
        "name": code,
        "description": fr,
        "attributes": {"label_fr": [fr], "label_ar": [ar], "label_en": [en], "annex": ["G"]},
    } for code, fr, ar, en, *_ in ROLES]
    roles.append({"name": "MFA_REQUIRED", "description": "Second factor (TOTP) mandatory at login",
                  "attributes": {}})
    users = [{
        "username": user,
        "enabled": True,
        "emailVerified": True,
        "firstName": first,
        "lastName": last,
        "email": f"{user}@demo.dd-erp.local",
        "attributes": {"locale": ["fr"], "demo": ["true"]},
        "credentials": [{"type": "password", "value": DEMO_PASSWORD, "temporary": False}],
        "realmRoles": [code, "default-roles-dd-erp"],
    } for code, user, first, last in [(r[0], r[4], r[5], r[6]) for r in ROLES if r[4]] + EXTRA_USERS]
    return {
        "realm": "dd-erp",
        "displayName": "D&D ERP",
        "enabled": True,
        "sslRequired": "external",
        "registrationAllowed": False,
        "resetPasswordAllowed": True,
        "rememberMe": False,
        "loginWithEmailAllowed": True,
        "duplicateEmailsAllowed": False,
        "internationalizationEnabled": True,
        "supportedLocales": ["fr", "ar", "en"],
        "defaultLocale": "fr",
        # Account lockout after repeated failures (§10 sécurité)
        "bruteForceProtected": True,
        "failureFactor": 5,
        "waitIncrementSeconds": 60,
        "maxFailureWaitSeconds": 900,
        "maxDeltaTimeSeconds": 43200,
        "permanentLockout": False,
        "passwordPolicy": "length(12) and upperCase(1) and lowerCase(1) and digits(1) and specialChars(1) and notUsername and passwordHistory(5)",
        # Expiring sessions
        "accessTokenLifespan": 300,
        "ssoSessionIdleTimeout": 1800,
        "ssoSessionMaxLifespan": 36000,
        "otpPolicyType": "totp",
        "otpPolicyAlgorithm": "HmacSHA1",
        "otpPolicyDigits": 6,
        "otpPolicyPeriod": 30,
        "otpSupportedApplications": ["totpAppFreeOTPName", "totpAppGoogleName", "totpAppMicrosoftAuthenticatorName"],
        "eventsEnabled": True,
        "eventsExpiration": 31536000,
        "adminEventsEnabled": True,
        "adminEventsDetailsEnabled": True,
        "enabledEventTypes": ["LOGIN", "LOGIN_ERROR", "LOGOUT", "CODE_TO_TOKEN", "CODE_TO_TOKEN_ERROR",
                              "UPDATE_PASSWORD", "UPDATE_TOTP", "REMOVE_TOTP", "USER_DISABLED_BY_TEMPORARY_LOCKOUT"],
        "roles": {"realm": roles},
        "clients": [
            {
                "clientId": "dd-erp-web",
                "name": "D&D ERP web application",
                "enabled": True,
                "publicClient": True,
                "standardFlowEnabled": True,
                "directAccessGrantsEnabled": False,
                "implicitFlowEnabled": False,
                "serviceAccountsEnabled": False,
                "redirectUris": WEB_REDIRECTS,
                "webOrigins": WEB_ORIGINS,
                "attributes": {
                    "pkce.code.challenge.method": "S256",
                    "post.logout.redirect.uris": "##".join(WEB_REDIRECTS),
                },
                "protocolMappers": [{
                    "name": "dd-erp-api-audience",
                    "protocol": "openid-connect",
                    "protocolMapper": "oidc-audience-mapper",
                    "config": {
                        "included.client.audience": "dd-erp-api",
                        "access.token.claim": "true",
                        "id.token.claim": "false",
                    },
                }, {
                    "name": "locale",
                    "protocol": "openid-connect",
                    "protocolMapper": "oidc-usermodel-attribute-mapper",
                    "config": {
                        "user.attribute": "locale", "claim.name": "locale", "jsonType.label": "String",
                        "access.token.claim": "true", "id.token.claim": "true", "userinfo.token.claim": "true",
                    },
                }],
            },
            {
                "clientId": "dd-erp-api",
                "name": "D&D ERP API (resource server)",
                "enabled": True,
                "bearerOnly": True,
                "publicClient": False,
                "standardFlowEnabled": False,
                "directAccessGrantsEnabled": False,
            },
        ],
        "users": users,
    }


if __name__ == "__main__":
    out = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "deploy/keycloak/dd-erp-realm.json")
    out.write_text(json.dumps(realm(), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {out} ({len(ROLES)} roles, {len([r for r in ROLES if r[4]]) + len(EXTRA_USERS)} demo users)")
