#!/usr/bin/env python3
"""Generate deploy/keycloak/dd-erp-realm.json (realm, clients, Annexe G roles, demo users).

Keycloak only authenticates users (OIDC, SSO, MFA). Fine-grained authorisation (permissions,
scopes, SoD) is managed by the ERP platform module; realm roles below are the Annexe G
role catalogue used to bootstrap ERP role assignments.

Demo users share the password DEMO_PASSWORD and must never exist in production.
"""
import json, pathlib, sys

DEMO_PASSWORD = "DemoErp2026!"
# Demo-only TOTP secret of the demo users holding an MFA role (RFC 6238, SHA-1, 6 digits, 30 s). The E2E login and
# the SSO integration test compute the one-time code from it. Never used outside the demonstration realm.
DEMO_OTP_SECRET = "DemoErpOtpSecret2026"

# Roles that require a second factor (same flag as app_role.mfa_required in the ERP role catalogue, ADR 0020):
# they are composites of the MFA_REQUIRED role tested by the conditional OTP step of the login flows.
MFA_ROLES = {"ERP_ADMIN", "SECURITY_ADMIN", "KEY_USER_FINANCE", "MANAGEMENT_CONTROLLER", "ACCOUNTANT", "HR_MANAGER",
             "EXECUTIVE", "TREASURER", "PAYROLL_OFFICER"}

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


AMR_MAPPER = {
    "name": "amr",
    "protocol": "openid-connect",
    "protocolMapper": "oidc-amr-mapper",
    "config": {"access.token.claim": "true", "id.token.claim": "true", "introspection.token.claim": "true"},
}


def execution(authenticator=None, requirement="REQUIRED", priority=10, flow=None, config=None):
    e = {"requirement": requirement, "priority": priority, "userSetupAllowed": False,
         "autheticatorFlow": flow is not None, "authenticatorFlow": flow is not None}
    if flow:
        e["flowAlias"] = flow
    else:
        e["authenticator"] = authenticator
    if config:
        e["authenticatorConfig"] = config
    return e


def flow(alias, description, executions, top=False):
    return {"alias": alias, "description": description, "providerId": "basic-flow", "topLevel": top,
            "builtIn": False, "authenticationExecutions": executions}


def flows():
    """Browser and direct-grant flows with a conditional one-time code (role MFA_REQUIRED) and AMR references."""
    return [
        flow("dd-erp browser", "SSO cookie, or password then conditional OTP", [
            execution("auth-cookie", "ALTERNATIVE", 10),
            execution(requirement="ALTERNATIVE", priority=20, flow="dd-erp browser forms"),
        ], top=True),
        flow("dd-erp browser forms", "Username / password then conditional OTP", [
            execution("auth-username-password-form", "REQUIRED", 10, config="dd-erp-amr-pwd"),
            execution(requirement="CONDITIONAL", priority=20, flow="dd-erp browser mfa"),
        ]),
        flow("dd-erp browser mfa", "OTP when the user holds MFA_REQUIRED", [
            execution("conditional-user-role", "REQUIRED", 10, config="dd-erp-mfa-role"),
            execution("auth-otp-form", "REQUIRED", 20, config="dd-erp-amr-otp"),
        ]),
        flow("dd-erp direct grant", "Password grant (test clients only) with conditional OTP", [
            execution("direct-grant-validate-username", "REQUIRED", 10),
            execution("direct-grant-validate-password", "REQUIRED", 20, config="dd-erp-amr-pwd"),
            execution(requirement="CONDITIONAL", priority=30, flow="dd-erp direct grant mfa"),
        ], top=True),
        flow("dd-erp direct grant mfa", "OTP parameter when the user holds MFA_REQUIRED", [
            execution("conditional-user-role", "REQUIRED", 10, config="dd-erp-mfa-role"),
            execution("direct-grant-validate-otp", "REQUIRED", 20, config="dd-erp-amr-otp"),
        ]),
    ]


def realm(production=False):
    roles = []
    for code, fr, ar, en, *_ in ROLES:
        role = {
            "name": code,
            "description": fr,
            "attributes": {"label_fr": [fr], "label_ar": [ar], "label_en": [en], "annex": ["G"]},
        }
        if code in MFA_ROLES:
            role["composite"] = True
            role["composites"] = {"realm": ["MFA_REQUIRED"]}
        roles.append(role)
    roles.append({"name": "MFA_REQUIRED", "description": "Second factor (TOTP) mandatory at login",
                  "attributes": {}})

    def credentials(code):
        creds = [{"type": "password", "value": DEMO_PASSWORD, "temporary": False}]
        if code in MFA_ROLES:
            creds.append({
                "type": "otp",
                "userLabel": "Démo (secret public de démonstration)",
                "secretData": json.dumps({"value": DEMO_OTP_SECRET}),
                "credentialData": json.dumps({"subType": "totp", "digits": 6, "counter": 0, "period": 30,
                                              "algorithm": "HmacSHA1"}),
            })
        return creds

    users = [{
        "username": user,
        "enabled": True,
        "emailVerified": True,
        "firstName": first,
        "lastName": last,
        "email": f"{user}@demo.dd-erp.local",
        "attributes": {"locale": ["fr"], "demo": ["true"]},
        "credentials": credentials(code),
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
        # The demo realm accepts a one-time code twice in its 30 s window (parallel E2E logins of the same demo
        # user); the production realm (--production) refuses any reuse.
        "otpPolicyCodeReusable": not production,
        "otpSupportedApplications": ["totpAppFreeOTPName", "totpAppGoogleName", "totpAppMicrosoftAuthenticatorName"],
        "eventsEnabled": True,
        "eventsExpiration": 31536000,
        "adminEventsEnabled": True,
        "adminEventsDetailsEnabled": True,
        "enabledEventTypes": ["LOGIN", "LOGIN_ERROR", "LOGOUT", "CODE_TO_TOKEN", "CODE_TO_TOKEN_ERROR",
                              "UPDATE_PASSWORD", "UPDATE_TOTP", "REMOVE_TOTP", "USER_DISABLED_BY_TEMPORARY_LOCKOUT"],
        # Login flows: password, then a one-time code when the user holds MFA_REQUIRED (directly or via a composite)
        "browserFlow": "dd-erp browser",
        "directGrantFlow": "dd-erp direct grant",
        "authenticationFlows": flows(),
        "authenticatorConfig": [
            {"alias": "dd-erp-mfa-role", "config": {"condUserRole": "MFA_REQUIRED", "negate": "false"}},
            {"alias": "dd-erp-amr-pwd", "config": {"default.reference.value": "pwd",
                                                   "default.reference.maxAge": "36000"}},
            {"alias": "dd-erp-amr-otp", "config": {"default.reference.value": "otp",
                                                   "default.reference.maxAge": "36000"}},
        ],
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
                }, AMR_MAPPER, {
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
        "users": [] if production else users,
    }


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    production = "--production" in sys.argv
    out = pathlib.Path(args[0] if args else "deploy/keycloak/dd-erp-realm.json")
    data = realm(production)
    out.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {out} ({len(ROLES)} roles, {len(data['users'])} demo users"
          f"{', production: no demo user, OTP never reusable' if production else ''})")
