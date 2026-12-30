package com.profitloop.blueauto;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.JsPromptResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.net.ssl.SSLException;

public class MainActivity extends Activity {
    private static final int REQUEST_CORE_PERMISSIONS = 550;
    private static final int GOLD = Color.rgb(255, 205, 92);
    private static final int CYAN = Color.rgb(78, 225, 255);
    private static final int VIOLET = Color.rgb(135, 92, 255);
    private static final int SURFACE = Color.rgb(15, 37, 70);
    private static final int BACKGROUND = Color.rgb(5, 18, 42);
    private static final String PAIRING_DIAGNOSTIC_KEY = "pairing_diagnostic_v254";
    private static final String MOCK_WORKSPACE_KEY = "bir_mock_workspace_v270";
    private static final String MOCK_OWNER_ENABLED_KEY = "bir_mock_owner_enabled_v270";
    private static final String MOCK_ROUTE_PROFILE_KEY = "bir_mock_route_profile_v270";
    private static final String MOCK_RETURN_PROFILE_KEY = "bir_mock_return_profile_v271";
    private static final String UI_LANGUAGE_KEY = "bir_ui_language_v271";
    private static final String OWNER_ADMIN_WORKSPACE_KEY = "bir_owner_admin_workspace_v280";
    private static final String SUPER_ADMIN_WORKSPACE_KEY = "bir_super_admin_workspace_v290";
    private static final String OWNER_ADMIN_RETURN_PROFILE_KEY = "bir_owner_admin_return_profile_v280";
    private static final String OWNER_SESSION_LAST_ACTIVITY_KEY = "bir_owner_session_last_activity_v281";
    private static final long OWNER_SESSION_IDLE_MS = 30L * 60_000L;
    private static final String ADMIN_PROFILE_ID = "__BIR_OWNER_ADMIN__";
    private static final String MOCK_OWNER_CODE_SHA256 = "207e4a9bca5e4073fa98e767a85bd937a63d9e2f62d2fe5e693360ab2ee3e3cd";
    private static final String MOCK_PROFILE_ID = "__BIR_MOCK_OWNER__";
    private static final String[] MOCK_REGION_CODES = {"AD", "CE", "ES", "EN", "LT", "NO", "NW", "OU", "SU", "SW"};
    private static final String[] MOCK_REGION_NAMES = {"Adamaoua", "Centre", "Est", "Extrême-Nord", "Littoral", "Nord", "Nord-Ouest", "Ouest", "Sud", "Sud-Ouest"};

    private TextView nativeStatus;
    private WebView webView;
    private AlertDialog managementDialog;
    private Button manageButton;
    private volatile boolean robotStartInProgress;
    private static boolean mockSessionAuthorized;
    private static boolean adminSessionAuthorized;
    private static boolean superAdminSessionAuthorized;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppConfig.migrateLegacyProfile(this);
        if (AppConfig.prefs(this).getBoolean(MOCK_WORKSPACE_KEY, false) && !mockOwnerEligible()) {
            AppConfig.prefs(this).edit().putBoolean(MOCK_WORKSPACE_KEY, false).commit();
        }
        applyRobotWindowPolicy();
        if (AppConfig.isPaired(this)) showControlScreen();
        else showPairingScreen(false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }


    private String ui(String fr, String en) {
        return "en".equalsIgnoreCase(AppConfig.prefs(this).getString(UI_LANGUAGE_KEY, "fr")) ? en : fr;
    }

    private String activationLockMessage(long remainingMs) {
        long minutes = Math.max(1L, (remainingMs + 59_999L) / 60_000L);
        return ui("Cinq codes incorrects. Nouvel essai possible dans " + minutes
                        + " min, sans effacer les données de l’app.",
                "Five incorrect codes. Try again in " + minutes
                        + " min without clearing app data.");
    }

    private void showPairingAdminActivation(TextView status, Button button) {
        long locked = PairingAttemptGuard.lockedForMs(this);
        if (locked > 0L) {
            status.setText(activationLockMessage(locked));
            status.setTextColor(GOLD);
            return;
        }
        EditText secret = field(ui("Code d’activation administrateur", "Administrator activation code"), "", true);
        secret.setSingleLine(false);
        secret.setMinLines(2);
        secret.setMaxLines(4);
        secret.setHorizontallyScrolling(false);
        CheckBox reveal = new CheckBox(this);
        reveal.setText(ui("Afficher le code pendant la saisie", "Show code while typing"));
        reveal.setTextColor(Color.WHITE);
        reveal.setOnCheckedChangeListener((control, checked) -> {
            secret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | (checked
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            secret.setSelection(secret.length());
        });
        LinearLayout content = verticalContainer();
        content.setPadding(dp(18), dp(8), dp(18), dp(4));
        content.addView(help(ui("Le code reste chiffré localement. Vous disposez de 5 essais; "
                        + "une erreur ne nécessite plus d’effacer les données de l’app.",
                "The code stays encrypted locally. You have 5 attempts; an error no longer "
                        + "requires clearing app data.")));
        content.addView(secret);
        content.addView(reveal);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(ui("Activation administrateur", "Administrator activation"))
                .setView(content)
                .setPositiveButton(ui("ENREGISTRER", "SAVE"), null)
                .setNegativeButton(ui("Annuler", "Cancel"), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = secret.getText().toString().trim();
            if (value.length() < 24) {
                secret.setError(ui("Code incomplet.", "Incomplete code."));
                return;
            }
            try {
                SecurePairingStore.save(this, value);
                secret.setText("");
                status.setText(ui("Téléphone activé. Vous pouvez ajouter le compte.",
                        "Phone activated. You can now add the account."));
                status.setTextColor(CYAN);
                button.setVisibility(View.GONE);
                dialog.dismiss();
            } catch (Exception error) {
                secret.setError(readable(error));
            }
        }));
        dialog.show();
    }

    private void openMockFromPairing(String code, TextView feedback) {
        if (!mockOwnerCodeMatches(code)) {
            feedback.setText(ui("Code MOCK incorrect.", "Incorrect MOCK code."));
            feedback.setTextColor(Color.rgb(255, 139, 152));
            return;
        }
        if (!AppConfig.hasProfiles(this)) {
            feedback.setText(ui("Ajoutez d’abord au moins un compte Blue réel sur ce téléphone.",
                    "Add at least one real Blue account on this phone first."));
            feedback.setTextColor(Color.rgb(255, 139, 152));
            return;
        }
        mockSessionAuthorized = true;
        touchOwnerSession();
        AppConfig.prefs(this).edit()
                .putString(MOCK_RETURN_PROFILE_KEY, AppConfig.profileId(this))
                .putBoolean(MOCK_OWNER_ENABLED_KEY, false)
                .putBoolean(MOCK_WORKSPACE_KEY, true)
                .commit();
        mockRouteProfile();
        final String ownerCode = code.trim();
        new Thread(() -> {
            try {
                JSONObject data = new ApiClient(MainActivity.this).ownerEnroll("MOCK_OWNER", ownerCode);
                String token = data.optString("owner_token", "");
                String entitlementId = data.optString("entitlement_id", "");
                if (!token.isEmpty() && !entitlementId.isEmpty()) {
                    SecureOwnerStore.save(MainActivity.this, "MOCK_OWNER", entitlementId, token);
                }
            } catch (Exception ignored) {
                // Production v2.6.7 has no owner endpoint yet. Local private MOCK remains available
                // until a separately authorized v2.8 Worker/D1 rollout enables server verification.
            }
        }, "BIR-MockOwnerEnroll-v280").start();
        recreate();
    }

    private boolean isOwnerAdminWorkspaceActive() {
        return adminSessionAuthorized && !ownerSessionExpired()
                && AppConfig.prefs(this).getBoolean(OWNER_ADMIN_WORKSPACE_KEY, false)
                && SecureOwnerStore.has(this, "OWNER_ADMIN");
    }

    private boolean isSuperAdminWorkspaceActive() {
        return superAdminSessionAuthorized && !ownerSessionExpired()
                && AppConfig.prefs(this).getBoolean(OWNER_ADMIN_WORKSPACE_KEY, false)
                && AppConfig.prefs(this).getBoolean(SUPER_ADMIN_WORKSPACE_KEY, false)
                && SecureOwnerStore.has(this, "SUPER_ADMIN");
    }

    private boolean ownerSessionExpired() {
        long last = AppConfig.prefs(this).getLong(OWNER_SESSION_LAST_ACTIVITY_KEY, 0L);
        return last > 0L && System.currentTimeMillis() - last >= OWNER_SESSION_IDLE_MS;
    }

    private void touchOwnerSession() {
        AppConfig.prefs(this).edit().putLong(OWNER_SESSION_LAST_ACTIVITY_KEY,
                System.currentTimeMillis()).apply();
    }

    private boolean expireOwnerSessionIfIdle() {
        if (!ownerSessionExpired()) return false;
        String returnProfile = AppConfig.prefs(this).getString(OWNER_ADMIN_RETURN_PROFILE_KEY, "");
        if (returnProfile.isEmpty()) {
            returnProfile = AppConfig.prefs(this).getString(MOCK_RETURN_PROFILE_KEY, "");
        }
        boolean hadOwnerSession = mockSessionAuthorized || adminSessionAuthorized || superAdminSessionAuthorized
                || AppConfig.prefs(this).getBoolean(MOCK_WORKSPACE_KEY, false)
                || AppConfig.prefs(this).getBoolean(OWNER_ADMIN_WORKSPACE_KEY, false)
                || AppConfig.prefs(this).getBoolean(SUPER_ADMIN_WORKSPACE_KEY, false);
        mockSessionAuthorized = false;
        adminSessionAuthorized = false;
        superAdminSessionAuthorized = false;
        AppConfig.prefs(this).edit()
                .putBoolean(MOCK_WORKSPACE_KEY, false)
                .putBoolean(OWNER_ADMIN_WORKSPACE_KEY, false)
                .putBoolean(SUPER_ADMIN_WORKSPACE_KEY, false)
                .remove(MOCK_RETURN_PROFILE_KEY)
                .remove(OWNER_ADMIN_RETURN_PROFILE_KEY)
                .remove(OWNER_SESSION_LAST_ACTIVITY_KEY).commit();
        if (!returnProfile.isEmpty()) AppConfig.activateProfile(this, returnProfile);
        return hadOwnerSession;
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        if (ownerSessionExpired()) {
            if (expireOwnerSessionIfIdle()) recreate();
            return;
        }
        if (mockSessionAuthorized || adminSessionAuthorized || superAdminSessionAuthorized) touchOwnerSession();
    }

    private void openOwnerAdminFromPairing(String code, TextView feedback) {
        if (!AppConfig.hasProfiles(this)) {
            feedback.setText(ui("Ajoutez d’abord au moins un compte Blue réel sur ce téléphone.",
                    "Add at least one real Blue account on this phone first."));
            feedback.setTextColor(Color.rgb(255, 139, 152));
            return;
        }
        if (code == null || code.trim().length() < 24) {
            feedback.setText(ui("Code ADMIN incomplet.", "Incomplete ADMIN code."));
            feedback.setTextColor(Color.rgb(255, 139, 152));
            return;
        }
        feedback.setTextColor(CYAN);
        feedback.setText(ui("Vérification cryptographique ADMIN auprès du serveur…",
                "Checking cryptographic ADMIN entitlement with the server…"));
        new Thread(() -> {
            try {
                JSONObject data = new ApiClient(this).ownerEnroll("OWNER_ADMIN", code.trim());
                String token = data.optString("owner_token", "");
                String entitlementId = data.optString("entitlement_id", "");
                SecureOwnerStore.save(this, "OWNER_ADMIN", entitlementId, token);
                adminSessionAuthorized = true;
                touchOwnerSession();
                AppConfig.prefs(this).edit()
                        .putString(OWNER_ADMIN_RETURN_PROFILE_KEY, AppConfig.profileId(this))
                        .putBoolean(OWNER_ADMIN_WORKSPACE_KEY, true).commit();
                runOnUiThread(this::recreate);
            } catch (Exception error) {
                runOnUiThread(() -> {
                    feedback.setTextColor(Color.rgb(255, 139, 152));
                    feedback.setText(ui("ADMIN non activé : ", "ADMIN not enabled: ") + readable(error)
                            + ui(". Si le Worker v2.8 n’est pas encore autorisé en production, cette fonction reste volontairement inactive.",
                            ". If the v2.8 Worker is not yet authorized in production, this feature intentionally stays inactive."));
                });
            }
        }, "BIR-OwnerAdminEnroll-v280").start();
    }

    private void openSuperAdminFromPairing(String code, TextView feedback) {
        if (!AppConfig.hasProfiles(this)) {
            feedback.setText(ui("Ajoutez d’abord au moins un compte Blue réel sur ce téléphone.",
                    "Add at least one real Blue account on this phone first."));
            feedback.setTextColor(Color.rgb(255, 139, 152)); return;
        }
        if (!SecureOwnerStore.has(this, "OWNER_ADMIN")) {
            feedback.setText(ui("Activez d’abord ADMIN sur ce même téléphone. SUPER-ADMIN est une promotion unique d’un ADMIN déjà autorisé.",
                    "Activate ADMIN on this same phone first. SUPER-ADMIN is a unique promotion of an already authorized ADMIN."));
            feedback.setTextColor(GOLD); return;
        }
        if (code == null || code.trim().length() < 24) {
            feedback.setText(ui("Code SUPER-ADMIN incomplet.", "Incomplete SUPER-ADMIN code."));
            feedback.setTextColor(Color.rgb(255, 139, 152)); return;
        }
        feedback.setTextColor(CYAN);
        feedback.setText(ui("Vérification de l’unique entitlement SUPER-ADMIN…", "Checking the unique SUPER-ADMIN entitlement…"));
        new Thread(() -> {
            try {
                JSONObject data = new ApiClient(this).ownerEnroll("SUPER_ADMIN", code.trim());
                String token = data.optString("owner_token", "");
                String entitlementId = data.optString("entitlement_id", "");
                SecureOwnerStore.save(this, "SUPER_ADMIN", entitlementId, token);
                superAdminSessionAuthorized = true; adminSessionAuthorized = false; touchOwnerSession();
                AppConfig.prefs(this).edit()
                        .putString(OWNER_ADMIN_RETURN_PROFILE_KEY, AppConfig.profileId(this))
                        .putBoolean(OWNER_ADMIN_WORKSPACE_KEY, true)
                        .putBoolean(SUPER_ADMIN_WORKSPACE_KEY, true).commit();
                runOnUiThread(this::recreate);
            } catch (Exception error) {
                runOnUiThread(() -> { feedback.setTextColor(Color.rgb(255, 139, 152));
                    feedback.setText(ui("SUPER-ADMIN non activé : ", "SUPER-ADMIN not enabled: ") + readable(error)); });
            }
        }, "BIR-SuperAdminEnroll-v290").start();
    }

    private void showPairingScreen(boolean addingAccount) {
        disposeWebView();
        ScrollView scroll = new ScrollView(this);
        applyMagicBackground(scroll);
        LinearLayout form = verticalContainer();
        scroll.addView(form);

        form.addView(title(ui("B.I.R. — AJOUTER / OUVRIR UN COMPTE", "B.I.R. — ADD / OPEN ACCOUNT")));
        form.addView(help(ui("Renseignez seulement votre identité Blue et le mode de ce téléphone.",
                "Enter only your Blue identity and this phone’s operating mode.")));

        EditText nodeCode = field(ui("Identifiant Blue (ex. OU3, DSM7_OU3, POS16_DSM7_OU3) — ou MOCK / ADMIN / SUPERADMIN",
                "Blue ID (e.g. OU3, DSM7_OU3, POS16_DSM7_OU3) — or MOCK / ADMIN / SUPERADMIN"), "", false);
        form.addView(nodeCode);

        EditText mockCode = field(ui("Code privé MOCK", "Private MOCK code"), "", true);
        mockCode.setVisibility(View.GONE);
        form.addView(mockCode);
        EditText adminCode = field(ui("Code privé ADMIN / SUPER-ADMIN propriétaire", "Private owner ADMIN / SUPER-ADMIN code"), "", true);
        adminCode.setVisibility(View.GONE);
        form.addView(adminCode);

        LinearLayout realFields = verticalContainer();
        EditText phone = field(ui("Numéro Blue de la SIM (9 chiffres)", "Blue SIM number (9 digits)"), "", false);
        EditText parent = field(ui("Supérieur direct (laisser vide si l’identifiant complet le contient)",
                "Direct superior (leave blank if included in the full ID)"), "", false);
        Spinner role = spinner(new String[]{"DAE", "DSM", "POS"});
        Spinner mode = spinner(new String[]{"REMOTE", "ROBOT"});
        Spinner simSlot = spinner(SimCallManager.slotLabels(this));
        EditText operatorPin = field(ui("PIN Blue obligatoire — 4 chiffres", "Required 4-digit Blue PIN"), "", true);
        operatorPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        CheckBox revealPin = new CheckBox(this);
        revealPin.setText(ui("Afficher le PIN pendant la saisie", "Show PIN while typing"));
        revealPin.setTextColor(Color.WHITE);
        revealPin.setOnCheckedChangeListener((control, checked) -> {
            operatorPin.setInputType(InputType.TYPE_CLASS_NUMBER | (checked
                    ? InputType.TYPE_NUMBER_VARIATION_NORMAL
                    : InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            operatorPin.setSelection(operatorPin.length());
        });
        TextView identityPreview = help(ui("Nom officiel : complétez l’identité et la filiation.",
                "Official name: complete the identity and lineage."));
        identityPreview.setTextColor(GOLD);

        realFields.addView(phone);
        realFields.addView(parent);
        realFields.addView(identityPreview);
        realFields.addView(label(ui("Rôle du compte", "Account role")));
        realFields.addView(role);
        realFields.addView(label(ui("Mode de ce téléphone", "This phone mode")));
        realFields.addView(mode);
        realFields.addView(operatorPin);
        realFields.addView(revealPin);
        LinearLayout robotFields = verticalContainer();
        robotFields.addView(label(ui("SIM utilisée par ce Robot", "SIM used by this Robot")));
        robotFields.addView(simSlot);
        realFields.addView(robotFields);
        form.addView(realFields);

        TextView feedback = help(ui("Les réglages techniques du serveur sont gérés automatiquement par B.I.R.",
                "B.I.R. manages server technical settings automatically."));
        form.addView(feedback);

        Button adminActivation = actionButton(ui("ACTIVATION ADMINISTRATEUR", "ADMINISTRATOR ACTIVATION"), VIOLET);
        boolean secretReady = false;
        try { secretReady = SecurePairingStore.read(this).trim().length() >= 24; } catch (Exception ignored) {}
        adminActivation.setVisibility(secretReady ? View.GONE : View.VISIBLE);
        adminActivation.setOnClickListener(v -> showPairingAdminActivation(feedback, adminActivation));
        form.addView(adminActivation);

        Button pair = actionButton(ui("CONTINUER", "CONTINUE"), GOLD);
        form.addView(pair);

        Runnable refreshIdentity = () -> {
            String requested = CamtelIdentity.normalize(nodeCode.getText().toString());
            if ("MOCK".equals(requested) || "ADMIN".equals(requested)
                    || "SUPERADMIN".equals(requested)) return;
            CamtelIdentity identity = CamtelIdentity.resolve(requested,
                    role.getSelectedItem().toString(), parent.getText().toString());
            identityPreview.setText(identity.valid
                    ? ui("Nom officiel vérifié : ", "Verified official name: ") + identity.officialNode
                    + (identity.officialParent.isEmpty() ? ""
                    : ui("\nSupérieur officiel : ", "\nOfficial superior: ") + identity.officialParent)
                    : ui("Filiation à compléter : ", "Lineage to complete: ") + identity.error);
            identityPreview.setTextColor(identity.valid ? CYAN : GOLD);
        };

        nodeCode.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable value) {
                String requested = value.toString().trim();
                boolean mock = "MOCK".equalsIgnoreCase(requested);
                boolean admin = "ADMIN".equalsIgnoreCase(requested) || "SUPERADMIN".equalsIgnoreCase(requested);
                mockCode.setVisibility(mock ? View.VISIBLE : View.GONE);
                adminCode.setVisibility(admin ? View.VISIBLE : View.GONE);
                realFields.setVisibility((mock || admin) ? View.GONE : View.VISIBLE);
                adminActivation.setVisibility((mock || admin) ? View.GONE : (hasPairingSecret() ? View.GONE : View.VISIBLE));
                feedback.setText(mock
                        ? ui("Accès propriétaire privé. Après enrôlement, MOCK apparaît dans la liste des comptes avec verrouillage après 30 minutes d’inactivité.",
                                "Private owner access. Once enrolled, MOCK appears in the account list and locks after 30 minutes of inactivity.")
                        : admin ? ui("Tour de contrôle propriétaire privée. ADMIN n’est pas un rôle Blue et exige un entitlement cryptographique serveur.",
                                "Private owner control tower. ADMIN is not a Blue role and requires a cryptographic server entitlement.")
                        : ui("Les réglages techniques du serveur sont gérés automatiquement par B.I.R.",
                                "B.I.R. manages server technical settings automatically."));
                refreshIdentity.run();
            }
        });

        parent.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable value) { refreshIdentity.run(); }
        });

        role.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parentView, View view, int position, long id) {
                refreshIdentity.run();
            }
            public void onNothingSelected(android.widget.AdapterView<?> parentView) {}
        });

        mode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parentView, View view, int position, long id) {
                robotFields.setVisibility("ROBOT".equals(mode.getSelectedItem().toString()) ? View.VISIBLE : View.GONE);
            }
            public void onNothingSelected(android.widget.AdapterView<?> parentView) {}
        });
        robotFields.setVisibility(View.GONE);
        refreshIdentity.run();

        pair.setOnClickListener(v -> {
            String node = CamtelIdentity.normalize(nodeCode.getText().toString());
            if ("MOCK".equals(node)) {
                openMockFromPairing(mockCode.getText().toString().trim(), feedback);
                return;
            }
            if ("ADMIN".equals(node)) {
                openOwnerAdminFromPairing(adminCode.getText().toString().trim(), feedback);
                return;
            }
            if ("SUPERADMIN".equals(node)) {
                openSuperAdminFromPairing(adminCode.getText().toString().trim(), feedback);
                return;
            }
            String sim = normalizeCameroonPhone(phone.getText().toString());
            if (!sim.matches("6\\d{8}")) {
                phone.setError(ui("Numéro Blue camerounais invalide.", "Invalid Cameroon Blue number."));
                phone.requestFocus();
                return;
            }
            String selectedRole = role.getSelectedItem().toString();
            String selectedMode = mode.getSelectedItem().toString();
            CamtelIdentity identity = CamtelIdentity.resolve(node, selectedRole,
                    parent.getText().toString());
            if (!identity.valid) {
                nodeCode.setError(identity.error);
                identityPreview.setText(ui("Filiation refusée : ", "Lineage rejected: ") + identity.error);
                identityPreview.setTextColor(Color.rgb(255, 139, 152));
                nodeCode.requestFocus();
                return;
            }
            String pin = operatorPin.getText().toString().trim();
            if (!pin.matches("\\d{4}")) {
                operatorPin.setError(ui("Le PIN Blue exact à 4 chiffres est obligatoire en Remote et en Robot.",
                        "The exact 4-digit Blue PIN is required in both Remote and Robot modes."));
                operatorPin.requestFocus();
                return;
            }
            String secret;
            try { secret = SecurePairingStore.read(this).trim(); } catch (Exception error) { secret = ""; }
            if (secret.length() < 24) {
                feedback.setText(ui("Activation administrateur requise une seule fois sur ce téléphone.",
                        "One-time administrator activation is required on this phone."));
                feedback.setTextColor(GOLD);
                adminActivation.setVisibility(View.VISIBLE);
                return;
            }
            String apiUrl = AppConfig.pairingApiUrl(this);
            int selectedSlot = simSlot.getSelectedItemPosition();
            pair.setEnabled(false);
            pair.setText(ui("CONNEXION…", "CONNECTING…"));
            feedback.setTextColor(CYAN);
            feedback.setText(ui("Appairage sécurisé Blue en cours…", "Secure Blue pairing in progress…"));
            final CamtelIdentity resolvedIdentity = identity;
            final String resolvedParent = identity.officialParent;
            final String pairingSecret = secret;
            new Thread(() -> {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("node_code", resolvedIdentity.officialNode);
                    payload.put("phone_number", sim);
                    payload.put("parent_node_code", resolvedParent);
                    payload.put("role", selectedRole);
                    payload.put("mode", selectedMode);
                    payload.put("pairing_secret", pairingSecret);
                    payload.put("device_name", Build.MANUFACTURER + " " + Build.MODEL);
                    JSONObject data = pairWithLegacyRecovery(
                            new ApiClient(this, apiUrl, ""), payload, resolvedIdentity);
                    String token = data.optString("device_token", "");
                    String deviceId = data.optString("device_id", "");
                    String canonicalNode = data.optString("node_code", resolvedIdentity.localNode);
                    String canonicalParent = data.optString("parent_node_code", resolvedParent);
                    if (token.isEmpty()) throw new IllegalStateException(ui("Jeton appareil absent.", "Device token missing."));
                    AppConfig.savePairing(this, deviceId, token, canonicalNode, sim, canonicalParent,
                            selectedRole, selectedMode, apiUrl, selectedSlot);
                    AppConfig.updateOfficialIdentity(this, AppConfig.profileId(this),
                            resolvedIdentity.officialNode, resolvedIdentity.officialParent);
                    SecurePairingStore.save(this, pairingSecret);
                    PairingAttemptGuard.reset(this);
                    SecurePinStore.save(this, pin);
                    String resultMessage;
                    if ("ROBOT".equals(selectedMode)) {
                        SimIdentityManager.Verification verification = SimIdentityManager.bindSelectedSim(this, AppConfig.profileId(this));
                        resultMessage = verification.valid
                                ? ui("Compte Robot ajouté et SIM liée.", "Robot account added and SIM linked.")
                                : ui("Compte ajouté. Vérifiez ensuite la SIM dans Gérer : ", "Account added. Verify the SIM in Manage: ") + verification.message;
                    } else {
                        resultMessage = ui("Compte Remote ajouté.", "Remote account added.");
                    }
                    final String message = resultMessage;
                    runOnUiThread(() -> {
                        toast(message);
                        recreate();
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        pair.setEnabled(true);
                        pair.setText(ui("RÉESSAYER", "TRY AGAIN"));
                        feedback.setTextColor(Color.rgb(255, 139, 152));
                        if (error instanceof ApiClient.ApiException
                                && "PAIRING_DENIED".equals(((ApiClient.ApiException) error).code)) {
                            SecurePairingStore.clear(this);
                            int remaining = PairingAttemptGuard.recordDenied(this);
                            adminActivation.setVisibility(View.VISIBLE);
                            feedback.setText(remaining > 0
                                    ? ui("Code incorrect. Il reste " + remaining
                                                    + " essai(s). Touchez Activation administrateur pour corriger le code.",
                                            "Incorrect code. " + remaining
                                                    + " attempt(s) remain. Tap Administrator activation to correct it.")
                                    : activationLockMessage(PairingAttemptGuard.lockedForMs(this)));
                        } else {
                            feedback.setText(ui("Échec de l’appairage : ", "Pairing failed: ") + readable(error));
                        }
                    });
                }
            }, "BIR-Pairing-v271").start();
        });

        if (addingAccount && AppConfig.hasProfiles(this)) {
            Button cancel = actionButton(ui("ANNULER — REVENIR", "CANCEL — GO BACK"), CYAN);
            cancel.setOnClickListener(v -> showControlScreen());
            form.addView(cancel);
        }
        setContentView(scroll);
    }

    /**
     * Production 2.9.2 stores some verified nodes as DSM1/POS1 relational keys. The app always
     * validates and displays the full official identity first, then retries once with those exact
     * legacy keys only when the old Worker proves that it cannot resolve the official alias.
     */
    private JSONObject pairWithLegacyRecovery(ApiClient api, JSONObject officialPayload,
                                              CamtelIdentity identity) throws Exception {
        try {
            return api.pair(officialPayload);
        } catch (ApiClient.ApiException error) {
            boolean oldWorkerAliasGap = "PHONE_ALREADY_USED".equals(error.code)
                    || "PARENT_NOT_FOUND".equals(error.code);
            boolean hasLegacyAlias = !identity.localNode.isEmpty()
                    && (!identity.legacyNode.equals(identity.officialNode)
                    || !identity.legacyParent.equals(identity.officialParent));
            if (!oldWorkerAliasGap || !hasLegacyAlias) throw error;
            ApiClient.ApiException last = error;
            String[] candidates = {identity.legacyNode, identity.localNode};
            for (String candidate : candidates) {
                if (candidate.isEmpty() || candidate.equals(identity.officialNode)) continue;
                JSONObject legacyPayload = new JSONObject(officialPayload.toString());
                legacyPayload.put("node_code", candidate);
                legacyPayload.put("parent_node_code", identity.legacyParent);
                try {
                    return api.pair(legacyPayload);
                } catch (ApiClient.ApiException retryError) {
                    last = retryError;
                }
            }
            throw last;
        }
    }

    private boolean hasPairingSecret() {
        try { return SecurePairingStore.read(this).trim().length() >= 24; }
        catch (Exception ignored) { return false; }
    }

    private void showPairingScreenLegacy(boolean addingAccount) {
        disposeWebView();
        ScrollView scroll = new ScrollView(this);
        applyMagicBackground(scroll);
        LinearLayout form = verticalContainer();
        scroll.addView(form);

        form.addView(title("BLUE MAGIC — APPAIRAGE SÉCURISÉ"));
        form.addView(help("Vérifiez l’adresse et le secret avant l’appairage. Le PIN Blue reste uniquement dans le Keystore du téléphone."));

        TextView installedVersion = help("VERSION INSTALLÉE : " + installedVersionLabel());
        installedVersion.setTextColor(CYAN);
        form.addView(installedVersion);

        TextView diagnostic = help(AppConfig.prefs(this).getString(PAIRING_DIAGNOSTIC_KEY,
                "DIAGNOSTIC : aucun test effectué sur cette installation."));
        diagnostic.setTextColor(GOLD);
        form.addView(diagnostic);

        EditText apiUrl = field("Adresse du serveur Blue Magic", AppConfig.pairingApiUrl(this), false);
        EditText nodeCode = field("Identifiant Blue (ex. OU3, DSM7 ou POS16)", "", false);
        EditText phone = field("Numéro SIM du compte (9 chiffres)", "", false);
        EditText parent = field("Supérieur : OU3 pour DSM / DSM7_OU3 pour PoS", "", false);
        Spinner role = spinner(new String[]{"DAE", "DSM", "POS"});
        Spinner mode = spinner(new String[]{"REMOTE", "ROBOT"});
        Spinner simSlot = spinner(SimCallManager.slotLabels(this));
        String savedActivation = "";
        try {
            savedActivation = SecurePairingStore.read(this);
        } catch (Exception ignored) {
        }
        EditText pairingSecret = field("Secret d’appairage", savedActivation, true);
        EditText operatorPin = field("PIN Blue 4 chiffres (Robot/Hybride)", "", true);
        operatorPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        form.addView(apiUrl);
        form.addView(nodeCode);
        form.addView(phone);
        form.addView(parent);
        form.addView(label("Rôle du compte"));
        form.addView(role);
        form.addView(label("Mode de ce téléphone"));
        form.addView(mode);
        form.addView(label("Slot contenant la SIM de ce compte"));
        form.addView(simSlot);
        form.addView(help("Le secret est conservé chiffré après un appairage réussi. Il reste vérifiable et modifiable ici."));
        form.addView(pairingSecret);
        form.addView(operatorPin);

        CheckBox revealSecrets = new CheckBox(this);
        revealSecrets.setText("Afficher le secret d’appairage et le PIN");
        revealSecrets.setTextColor(Color.WHITE);
        revealSecrets.setOnCheckedChangeListener((button, checked) -> {
            pairingSecret.setInputType(InputType.TYPE_CLASS_TEXT | (checked
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            operatorPin.setInputType(InputType.TYPE_CLASS_NUMBER | (checked
                    ? InputType.TYPE_NUMBER_VARIATION_NORMAL
                    : InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            pairingSecret.setSelection(pairingSecret.length());
            operatorPin.setSelection(operatorPin.length());
        });
        form.addView(revealSecrets);

        TextView feedback = help("ROBOT est le mode polyvalent : il exécute les commandes et peut aussi en créer. REMOTE est uniquement une télécommande. Chaque compte conserve séparément son PIN et son slot SIM.");
        form.addView(feedback);

        Button testServer = actionButton("VÉRIFIER LE SERVEUR", CYAN);
        form.addView(testServer);
        testServer.setOnClickListener(v -> {
            String selectedApiUrl = AppConfig.normalizeApiUrl(apiUrl.getText().toString());
            if (!selectedApiUrl.toLowerCase(Locale.ROOT).startsWith("https://")) {
                showPairingIssue(scroll, apiUrl, feedback, diagnostic,
                        "LOCAL_API_INVALID", "L’adresse du serveur doit commencer par https://");
                return;
            }
            testServer.setEnabled(false);
            testServer.setText("VÉRIFICATION EN COURS…");
            updatePairingDiagnostic(diagnostic, "SERVER_CHECK_SENT",
                    "Connexion au serveur depuis ce téléphone en cours.");
            new Thread(() -> {
                try {
                    JSONObject health = new ApiClient(this, selectedApiUrl, "").health();
                    String service = health.optString("service", "serveur");
                    String version = health.optString("version", "version inconnue");
                    String database = health.optString("database", "état D1 inconnu");
                    runOnUiThread(() -> {
                        testServer.setEnabled(true);
                        testServer.setText("SERVEUR VÉRIFIÉ — RETESTER");
                        String message = "Connexion HTTPS réussie : " + service + " • " + version
                                + " • D1 " + database + ".";
                        feedback.setTextColor(CYAN);
                        feedback.setText(message);
                        updatePairingDiagnostic(diagnostic, "SERVER_CHECK_OK", message);
                        toast(message);
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        testServer.setEnabled(true);
                        testServer.setText("ÉCHEC SERVEUR — RETESTER");
                        String code = diagnosticCode(error, "SERVER_CHECK");
                        String message = "Connexion serveur impossible : " + readable(error);
                        feedback.setTextColor(Color.rgb(255, 139, 152));
                        feedback.setText(message);
                        updatePairingDiagnostic(diagnostic, code, message);
                        showDiagnosticDialog(code, message);
                    });
                }
            }).start();
        });

        Button pair = actionButton("APPAIRER CE TÉLÉPHONE", GOLD);
        form.addView(pair);
        pair.setOnClickListener(v -> {
            updatePairingDiagnostic(diagnostic, "PAIR_CLICK_RECEIVED",
                    "Le bouton APPAIRER fonctionne. Validation locale du formulaire en cours.");
            String node = nodeCode.getText().toString().trim().toUpperCase();
            String sim = normalizeCameroonPhone(phone.getText().toString());
            String selectedRole = role.getSelectedItem().toString();
            String selectedMode = mode.getSelectedItem().toString();
            String parentNode = "DAE".equals(selectedRole)
                    ? "" : parent.getText().toString().trim().toUpperCase();
            String secret = pairingSecret.getText().toString().trim();
            String pin = operatorPin.getText().toString().trim();
            int selectedSlot = simSlot.getSelectedItemPosition();

            if (!node.matches("[A-Z0-9/_-]{3,64}")) {
                showPairingIssue(scroll, nodeCode, feedback, diagnostic,
                        "LOCAL_NODE_INVALID", "Le code local doit contenir au moins 3 lettres ou chiffres.");
                return;
            }
            if (!sim.matches("6\\d{8}")) {
                showPairingIssue(scroll, phone, feedback, diagnostic,
                        "LOCAL_PHONE_INVALID",
                        "Saisissez un numéro camerounais valide de 9 chiffres commençant par 6.");
                return;
            }
            phone.setText(sim);
            if (!"DAE".equals(selectedRole) && !parentNode.matches("[A-Z0-9/_-]{3,64}")) {
                showPairingIssue(scroll, parent, feedback, diagnostic,
                        "LOCAL_PARENT_REQUIRED",
                        "Un DSM doit indiquer son DAE supérieur et un PoS son DSM supérieur.");
                return;
            }
            if (!parentNode.isEmpty() && parentNode.equals(node)) {
                showPairingIssue(scroll, parent, feedback, diagnostic,
                        "LOCAL_PARENT_EQUALS_NODE",
                        "Le supérieur doit être différent du compte en cours d’appairage.");
                return;
            }
            if (secret.length() < 24) {
                showPairingIssue(scroll, pairingSecret, feedback, diagnostic,
                        "LOCAL_SECRET_INCOMPLETE", "Le secret d’appairage est absent ou incomplet.");
                return;
            }
            String selectedApiUrl = AppConfig.normalizeApiUrl(apiUrl.getText().toString());
            if (!selectedApiUrl.toLowerCase(Locale.ROOT).startsWith("https://")) {
                showPairingIssue(scroll, apiUrl, feedback, diagnostic,
                        "LOCAL_API_INVALID", "L’adresse du serveur doit commencer par https://");
                return;
            }
            if ("ROBOT".equals(selectedMode) && !pin.matches("\\d{4}")) {
                showPairingIssue(scroll, operatorPin, feedback, diagnostic,
                        "LOCAL_PIN_INVALID", "Un Robot doit recevoir le PIN Blue exact à 4 chiffres.");
                return;
            }

            pair.setEnabled(false);
            pair.setText("APPAIRAGE EN COURS…");
            feedback.setTextColor(CYAN);
            feedback.setText("Connexion sécurisée à " + selectedApiUrl + "…");
            updatePairingDiagnostic(diagnostic, "PAIR_REQUEST_SENT",
                    "Formulaire valide. Requête HTTPS d’appairage envoyée au serveur.");
            toast("Demande d’appairage envoyée. Patientez quelques secondes.");
            new Thread(() -> {
                String stage = "PAIR_NETWORK";
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("node_code", node);
                    payload.put("phone_number", sim);
                    payload.put("parent_node_code", parentNode);
                    payload.put("role", selectedRole);
                    payload.put("mode", selectedMode);
                    payload.put("pairing_secret", secret);
                    payload.put("device_name", Build.MANUFACTURER + " " + Build.MODEL);
                    JSONObject data = new ApiClient(this, selectedApiUrl, "").pair(payload);
                    stage = "PAIR_SERVER_RESPONSE";
                    String token = data.optString("device_token", "");
                    String deviceId = data.optString("device_id", "");
                    String canonicalNode = data.optString("node_code", node);
                    String canonicalParent = data.optString("parent_node_code", parentNode);
                    if (token.isEmpty()) throw new IllegalStateException("Jeton appareil absent.");
                    stage = "PAIR_LOCAL_PROFILE_SAVE";
                    AppConfig.savePairing(this, deviceId, token, canonicalNode, sim, canonicalParent,
                            selectedRole, selectedMode, selectedApiUrl, selectedSlot);
                    AppConfig.updateOfficialIdentity(this, AppConfig.profileId(this),
                            data.optString("official_node_code", canonicalNode),
                            data.optString("official_parent_node_code", canonicalParent));
                    stage = "PAIR_LOCAL_SECRET_SAVE";
                    SecurePairingStore.save(this, secret);
                    if (!pin.isEmpty()) SecurePinStore.save(this, pin);
                    stage = "PAIR_SIM_BINDING";
                    SimIdentityManager.Verification simVerification =
                            SimIdentityManager.bindSelectedSim(this, AppConfig.profileId(this));
                    runOnUiThread(() -> {
                        updatePairingDiagnostic(diagnostic, "PAIRING_COMPLETE",
                                "Serveur accepté, profil enregistré et écran de contrôle prêt.");
                        Toast.makeText(this, "REMOTE".equals(selectedMode)
                                ? "Téléphone appairé en mode Remote."
                                : simVerification.valid
                                ? "Téléphone appairé et SIM liée au bon slot."
                                : "Compte appairé, mais Robot arrêté : " + simVerification.message,
                                Toast.LENGTH_LONG).show();
                        recreate();
                    });
                } catch (Exception error) {
                    String failedStage = stage;
                    runOnUiThread(() -> {
                        pair.setEnabled(true);
                        pair.setText("RÉESSAYER L’APPAIRAGE");
                        String code = diagnosticCode(error, failedStage);
                        String message = "Échec de l’appairage : " + readable(error);
                        feedback.setTextColor(Color.rgb(255, 139, 152));
                        feedback.setText(message);
                        updatePairingDiagnostic(diagnostic, code, message);
                        showDiagnosticDialog(code, message);
                        scroll.post(() -> scroll.smoothScrollTo(0, feedback.getTop()));
                    });
                }
            }).start();
        });

        if (addingAccount && AppConfig.hasProfiles(this)) {
            Button cancel = actionButton("ANNULER — REVENIR AU COMPTE ACTIF", CYAN);
            cancel.setOnClickListener(v -> showControlScreen());
            form.addView(cancel);
        }

        setContentView(scroll);
    }

    private void showPairingIssue(ScrollView scroll, View target, TextView feedback,
                                  TextView diagnostic, String code, String message) {
        feedback.setTextColor(Color.rgb(255, 139, 152));
        feedback.setText("À corriger : " + message);
        if (target instanceof EditText) ((EditText) target).setError(message);
        target.requestFocus();
        updatePairingDiagnostic(diagnostic, code, message);
        showDiagnosticDialog(code, message);
        scroll.post(() -> scroll.smoothScrollTo(0, Math.max(0, target.getTop() - dp(18))));
    }

    private void updatePairingDiagnostic(TextView diagnostic, String code, String message) {
        String timestamp = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        String report = "DIAGNOSTIC " + timestamp + " • " + code + "\n" + message;
        AppConfig.prefs(this).edit().putString(PAIRING_DIAGNOSTIC_KEY, report).commit();
        diagnostic.setText(report);
    }

    private void showDiagnosticDialog(String code, String message) {
        new AlertDialog.Builder(this)
                .setTitle("Diagnostic d’appairage — " + code)
                .setMessage(message + "\n\nNotez ou photographiez ce code. Aucun secret n’est affiché.")
                .setPositiveButton("COMPRIS", null)
                .show();
    }

    private static String diagnosticCode(Exception error, String stage) {
        if (error instanceof ApiClient.ApiException) {
            String code = ((ApiClient.ApiException) error).code;
            return code == null || code.trim().isEmpty() ? "API_ERROR" : code;
        }
        if (error instanceof UnknownHostException) return "NETWORK_DNS";
        if (error instanceof SocketTimeoutException) return "NETWORK_TIMEOUT";
        if (error instanceof SSLException) return "NETWORK_TLS";
        if (error instanceof ConnectException) return "NETWORK_CONNECT";
        return stage == null || stage.trim().isEmpty() ? "PAIR_UNKNOWN" : stage;
    }

    private static String normalizeCameroonPhone(String value) {
        String digits = value == null ? "" : value.replaceAll("\\D", "");
        if (digits.length() == 12 && digits.startsWith("237")) return digits.substring(3);
        return digits;
    }

    @SuppressWarnings("deprecation")
    private String installedVersionLabel() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            long versionCode = Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            return info.versionName + " • versionCode " + versionCode;
        } catch (Exception error) {
            return "version inconnue • " + error.getClass().getSimpleName();
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void showControlScreen() {
        disposeWebView();
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        applyMagicBackground(page);
        page.setPadding(0, 0, 0, 0);
        nativeStatus = help("");
        nativeStatus.setTextColor(CYAN);
        nativeStatus.setTextSize(12);
        nativeStatus.setPadding(dp(4), 0, dp(4), dp(3));
        page.addView(nativeStatus);
        nativeStatus.setVisibility(View.GONE);

        LinearLayout compactBar = new LinearLayout(this);
        compactBar.setOrientation(LinearLayout.HORIZONTAL);
        int visibleAccountCount = AppConfig.profileCount(this)
                + (SecureOwnerStore.has(this, "MOCK_OWNER") ? 1 : 0)
                + (SecureOwnerStore.has(this, "OWNER_ADMIN") ? 1 : 0);
        Button accounts = actionButton(ui("COMPTES (" + visibleAccountCount + ")",
                "ACCOUNTS (" + visibleAccountCount + ")"), GOLD);
        manageButton = actionButton(ui("☰ GÉRER", "☰ MANAGE"), VIOLET);
        compactBar.addView(manageButton, weighted());
        compactBar.addView(accounts, weighted());
        page.addView(compactBar);
        compactBar.setVisibility(Build.VERSION.SDK_INT <= Build.VERSION_CODES.O
                ? View.VISIBLE : View.GONE);

        webView = new WebView(this);
        webView.setBackgroundColor(BACKGROUND);
        page.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);

        accounts.setOnClickListener(v -> showAccountManager());
        manageButton.setOnClickListener(v -> setManagementOpen(true));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        AppConfig.setUserAgent(this, settings.getUserAgentString());
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        webView.addJavascriptInterface(new NativeBridge(), "AndroidBridge");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Confirmation Blue Magic")
                        .setMessage(message)
                        .setPositiveButton("CONFIRMER", (dialog, which) -> result.confirm())
                        .setNegativeButton("ANNULER", (dialog, which) -> result.cancel())
                        .setOnCancelListener(dialog -> result.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView view, String url, String message, String defaultValue, JsPromptResult result) {
                final String promptMessage = message == null ? "" : message;
                final String normalizedPrompt = promptMessage.toLowerCase(Locale.ROOT);
                final boolean commissionPrompt = normalizedPrompt.contains("commission")
                        || normalizedPrompt.contains("taux") || normalizedPrompt.contains("rate");
                final boolean supportPrompt = normalizedPrompt.contains("décrivez très simplement")
                        || normalizedPrompt.contains("decrivez tres simplement")
                        || normalizedPrompt.contains("describe the problem")
                        || normalizedPrompt.contains("secours") || normalizedPrompt.contains("sav");
                final EditText input = new EditText(MainActivity.this);
                if (commissionPrompt) {
                    input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                    input.setSelectAllOnFocus(true);
                } else {
                    input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                            | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                    input.setMinLines(3);
                    input.setMaxLines(6);
                    input.setSingleLine(false);
                }
                input.setText(defaultValue == null ? "" : defaultValue);
                int pad = dp(18); input.setPadding(pad, dp(8), pad, dp(8));
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(commissionPrompt ? "Taux de commission"
                                : supportPrompt ? "Secours / SAV" : "Saisie B.I.R.")
                        .setMessage(promptMessage)
                        .setView(input)
                        .setPositiveButton(commissionPrompt ? "VALIDER LE TAUX"
                                : supportPrompt ? "ENVOYER" : "VALIDER",
                                (dialog, which) -> result.confirm(input.getText().toString().trim()))
                        .setNegativeButton("ANNULER", (dialog, which) -> result.cancel())
                        .setOnCancelListener(dialog -> result.cancel())
                        .show();
                return true;
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                Uri uri = Uri.parse(url);
                return !"file".equalsIgnoreCase(uri.getScheme())
                        || uri.getPath() == null || !uri.getPath().startsWith("/android_asset/");
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                return !"file".equalsIgnoreCase(uri.getScheme())
                        || uri.getPath() == null || !uri.getPath().startsWith("/android_asset/");
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) nativeStatus.setText("Interface Android intégrée indisponible; relancez Blue Magic.");
            }

        });
        webView.loadUrl("file:///android_asset/index.html");
        refreshNativeStatus();
    }

    private void setManagementOpen(boolean opening) {
        if (opening) {
            showManagementCenter();
            return;
        }
        if (managementDialog != null && managementDialog.isShowing()) {
            managementDialog.dismiss();
        }
        managementDialog = null;
        if (manageButton != null) manageButton.setText("☰ GÉRER");
    }

    /**
     * Responsive native management center.
     *
     * The previous implementation inserted a fixed 260dp ScrollView above the WebView. On short
     * Android 6 terminals that consumed most of the usable height. This dialog keeps the dashboard
     * intact, groups actions by intent and uses two compact columns whenever the screen is wide
     * enough. Ultra-narrow screens automatically fall back to one column without hiding actions.
     */
    private void showManagementCenter() {
        if (managementDialog != null && managementDialog.isShowing()) return;

        final boolean robotMode = AppConfig.isRobotMode(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.VERTICAL);
        tools.setPadding(dp(10), dp(6), dp(10), dp(12));
        scroll.addView(tools);

        TextView intro = help(AppConfig.officialNodeCode(this) + " • "
                + AppConfig.displayMode(AppConfig.mode(this))
                + " • SIM " + (AppConfig.simSlot(this) + 1)
                + "\nActions regroupées pour rester lisibles même sur les petits téléphones.");
        intro.setTextColor(CYAN);
        intro.setPadding(dp(2), 0, dp(2), dp(4));
        tools.addView(intro);

        tools.addView(managementSectionTitle("COMPTE & SIM"));
        Button accounts = managementActionButton("👥 COMPTES (" + AppConfig.profileCount(this) + ")", GOLD);
        Button addAccount = managementActionButton("＋ AJOUTER COMPTE", CYAN);
        addManagementPair(tools, accounts, addAccount);
        Button verifySim = managementActionButton("🔗 VÉRIFIER / LIER SIM", VIOLET);
        Button repairPairing = managementActionButton("🛠 RÉPARER APPAIRAGE", CYAN);
        addManagementFull(tools, repairPairing);
        Button switchMode = managementActionButton(AppConfig.isRobotMode(this)
                ? "↔ PASSER EN REMOTE" : "↔ PASSER EN ROBOT", GOLD);
        addManagementFull(tools, switchMode);

        tools.addView(managementSectionTitle("PIN BLUE LOCAL"));
        Button pinSettings = managementActionButton("🔐 ENREGISTRER / CORRIGER LE PIN", GOLD);
        addManagementFull(tools, pinSettings);
        Button networkPinChange = null;
        Button networkPinReset = null;
        Button prepare = null;
        Button battery = null;
        Button toggle = null;
        if (robotMode) {
            tools.addView(managementSectionTitle("OPÉRATIONS PIN CAMTEL"));
            networkPinChange = managementActionButton("🔁 MODIFIER LE PIN CAMTEL", CYAN);
            addManagementFull(tools, networkPinChange);
            networkPinReset = managementActionButton("🆘 DEMANDER RESET PIN", VIOLET);
            addManagementFull(tools, networkPinReset);

            tools.addView(managementSectionTitle("ROBOT & TÉLÉPHONE"));
            prepare = managementActionButton("1. AUTORISATIONS", GOLD);
            battery = managementActionButton("🔋 BATTERIE SANS RESTRICTION", CYAN);
            // Autorisations, batterie et démarrage sont désormais visibles directement dans la Tour de contrôle.
            toggle = managementActionButton(AppConfig.robotEnabled(this)
                    ? "■ ARRÊTER ROBOT" : "▶ DÉMARRER ROBOT", VIOLET);
        }

        tools.addView(managementSectionTitle("FILES & SÉCURITÉ"));
        Button pendingOperations = managementActionButton("⏳ FILES / ANNULER OPÉRATION BLOQUÉE", GOLD);
        addManagementFull(tools, pendingOperations);

        managementDialog = new AlertDialog.Builder(this)
                .setTitle("Blue Magic — Centre de gestion")
                .setView(scroll)
                .setNegativeButton("FERMER", null)
                .create();
        managementDialog.setOnDismissListener(dialog -> {
            managementDialog = null;
            if (manageButton != null) manageButton.setText("☰ GÉRER");
        });
        managementDialog.setOnShowListener(dialog -> {
            if (manageButton != null) manageButton.setText("✕ FERMER");
            android.view.Window window = managementDialog.getWindow();
            if (window != null) {
                float density = getResources().getDisplayMetrics().density;
                int screenWidth = getResources().getDisplayMetrics().widthPixels;
                int screenHeight = getResources().getDisplayMetrics().heightPixels;
                int width = Math.min(screenWidth - Math.round(12 * density), dp(620));
                int height = Math.min(Math.round(screenHeight * 0.88f), dp(650));
                window.setLayout(Math.max(dp(260), width), Math.max(dp(300), height));
            }
        });

        accounts.setOnClickListener(v -> { setManagementOpen(false); showAccountManager(); });
        addAccount.setOnClickListener(v -> { setManagementOpen(false); showPairingScreen(true); });
        verifySim.setOnClickListener(v -> { setManagementOpen(false); confirmAndBindCurrentSim(); });
        repairPairing.setOnClickListener(v -> { setManagementOpen(false); showPairingRepairDialog(); });
        switchMode.setOnClickListener(v -> { setManagementOpen(false); showModeSwitcher(); });
        pendingOperations.setOnClickListener(v -> { setManagementOpen(false); showPendingOperations(); });
        pinSettings.setOnClickListener(v -> { setManagementOpen(false); showPinEditorDialog(); });
        if (robotMode) {
            final Button changeButton = networkPinChange;
            final Button resetButton = networkPinReset;
            final Button permissionButton = prepare;
            final Button batteryButton = battery;
            final Button toggleButton = toggle;
            changeButton.setOnClickListener(v -> { setManagementOpen(false); showOperatorPinChangeDialog(); });
            resetButton.setOnClickListener(v -> { setManagementOpen(false); confirmResetOperatorPin(); });
            permissionButton.setOnClickListener(v -> { setManagementOpen(false); prepareRobotPermissions(); });
            batteryButton.setOnClickListener(v -> { setManagementOpen(false); openBatterySettings(); });
            toggleButton.setOnClickListener(v -> toggleRobotFromManagement());
        }

        managementDialog.show();
    }

    private TextView managementSectionTitle(String text) {
        TextView title = label(text);
        title.setTextColor(CYAN);
        title.setTextSize(10);
        title.setPadding(dp(3), dp(10), dp(3), dp(3));
        return title;
    }

    private Button managementActionButton(String text, int color) {
        Button button = actionButton(text, color);
        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        button.setTextSize(widthDp < 340f ? 9f : 10f);
        button.setMinHeight(dp(widthDp < 340f ? 40 : 44));
        button.setSingleLine(false);
        button.setMaxLines(2);
        button.setGravity(android.view.Gravity.CENTER);
        button.setPadding(dp(4), dp(2), dp(4), dp(2));
        return button;
    }

    private void addManagementPair(LinearLayout parent, Button left, Button right) {
        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        if (widthDp < 290f) {
            addManagementFull(parent, left);
            addManagementFull(parent, right);
            return;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(left, weighted());
        row.addView(right, weighted());
        parent.addView(row);
    }

    private void addManagementFull(LinearLayout parent, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(2), dp(3), dp(2), dp(3));
        parent.addView(button, params);
    }

    private void toggleRobotFromManagement() {
        if (AppConfig.robotEnabled(this)) {
            if (isActiveUssdForCurrentProfile()) {
                toast("Une transaction USSD est en cours. Attendez son résultat avant d’arrêter ce Robot.");
                return;
            }
            RobotService.stop(this);
        } else {
            if (!AppConfig.isRobotMode(this)) {
                toast("Ce compte est en mode REMOTE. Passez-le d’abord en mode ROBOT.");
                return;
            }
            if (!startRobotSafely()) return;
        }
        setManagementOpen(false);
        applyRobotWindowPolicy();
        refreshNativeStatus();
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            toast("Choisissez Blue Magic puis « Sans restriction » / « Ne pas optimiser » si disponible.");
        } catch (Exception error) {
            toast("Ouvrez Batterie > Blue Magic > Sans restriction / Ne pas optimiser.");
        }
    }

    private void showPinEditorDialog() {
        if (!canModifyActiveProfile()) return;

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), 0);

        TextView explanation = help("Ce PIN reste chiffré dans ce téléphone. Il n’est jamais envoyé au serveur ni au JavaScript.");
        explanation.setTextColor(Color.DKGRAY);
        content.addView(explanation);

        EditText pin = field("Nouveau PIN Blue (4 chiffres)", "", true);
        pin.setTextColor(Color.BLACK);
        pin.setHintTextColor(Color.DKGRAY);
        pin.setBackgroundColor(Color.rgb(238, 243, 250));
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        content.addView(pin);

        CheckBox reveal = new CheckBox(this);
        reveal.setText("Afficher le PIN pendant la saisie");
        reveal.setTextColor(Color.WHITE);
        reveal.setOnCheckedChangeListener((button, checked) -> {
            pin.setInputType(InputType.TYPE_CLASS_NUMBER | (checked
                    ? InputType.TYPE_NUMBER_VARIATION_NORMAL
                    : InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            pin.setSelection(pin.length());
        });
        content.addView(reveal);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("PIN Blue — " + AppConfig.officialNodeCode(this))
                .setView(content)
                .setPositiveButton("ENREGISTRER", null)
                .setNegativeButton("Annuler", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String value = pin.getText().toString().trim();
                    try {
                        SecurePinStore.save(this, value);
                        AppConfig.setPinBlocked(this, false);
                        pin.setText("");
                        dialog.dismiss();
                        toast("PIN chiffré enregistré. Arrêt d’urgence levé.");
                        refreshNativeStatus();
                    } catch (Exception error) {
                        pin.setError(readable(error));
                        pin.requestFocus();
                    }
                }));
        dialog.show();
    }

    private void showOperatorPinChangeDialog() {
        if (!AppConfig.isRobotMode(this) || !canModifyActiveProfile()) {
            toast("La modification du PIN réseau s’effectue uniquement sur le téléphone Robot de cette SIM.");
            return;
        }
        if (!SecurePinStore.hasPin(this, AppConfig.profileId(this))) {
            toast("Enregistrez d’abord le PIN Blue actuel dans le stockage local sécurisé.");
            return;
        }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), 0);
        content.addView(help("Le nouveau PIN reste chiffré sur ce Robot et n’est jamais envoyé au Worker, à D1 ni au JavaScript."));
        EditText first = field("Nouveau PIN Blue (4 chiffres)", "", true);
        EditText second = field("Confirmer le nouveau PIN", "", true);
        first.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        second.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        content.addView(first); content.addView(second);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Changer le PIN réseau — " + AppConfig.nodeCode(this))
                .setView(content).setPositiveButton("LANCER LA MODIFICATION", null)
                .setNegativeButton("Annuler", null).create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String a = first.getText().toString().trim();
            String b = second.getText().toString().trim();
            if (!a.matches("\\d{4}") || !a.equals(b)) { second.setError("Les deux PIN de 4 chiffres doivent être identiques."); return; }
            try { PendingPinChangeStore.save(this, AppConfig.profileId(this), a); }
            catch (Exception error) { second.setError(readable(error)); return; }
            first.setText(""); second.setText(""); dialog.dismiss();
            queueLocalMaintenance("MODIFY_PIN_LOCAL", "Modification PIN Blue mise en file.");
        }));
        dialog.show();
    }

    private void confirmResetOperatorPin() {
        if (!AppConfig.isRobotMode(this) || !canModifyActiveProfile()) return;
        new AlertDialog.Builder(this).setTitle("Demander un reset PIN ?")
                .setMessage("Blue Magic exécutera *550*5*1# sur la SIM active. Le PIN provisoire reçu par SMS restera local au téléphone et ne sera pas envoyé au serveur.")
                .setPositiveButton("CONFIRMER", (d,w) -> queueLocalMaintenance("RESET_PIN_SELF", "Reset PIN mis en file."))
                .setNegativeButton("Annuler", null).show();
    }

    private void queueLocalMaintenance(String requestType, String confirmation) {
        new Thread(() -> {
            try {
                OfflineRobotEngine.queueMaintenance(this, requestType);
                RobotService.startEnabled(this);
                runOnUiThread(() -> toast(confirmation));
            } catch (Exception error) {
                if ("MODIFY_PIN_LOCAL".equals(requestType)) PendingPinChangeStore.clear(this, AppConfig.profileId(this));
                runOnUiThread(() -> toast("Commande refusée : " + readable(error)));
            }
        }).start();
    }


    private boolean mockOwnerEnrolled() {
        return mockSessionAuthorized;
    }

    private boolean mockOwnerEligible() {
        // MOCK is deliberately independent from every real Blue identity. It becomes available
        // only after the high-entropy owner code has been enrolled on this physical installation.
        return mockOwnerEnrolled() && AppConfig.hasProfiles(this);
    }

    private boolean isMockWorkspaceActive() {
        return mockOwnerEligible() && AppConfig.prefs(this).getBoolean(MOCK_WORKSPACE_KEY, false);
    }

    private void setMockWorkspaceActive(boolean active) {
        AppConfig.prefs(this).edit().putBoolean(MOCK_WORKSPACE_KEY, active && mockOwnerEligible()).commit();
    }

    private boolean isDaeProfile(String profileId) {
        return profileId != null && !profileId.isEmpty()
                && AppConfig.isPaired(this, profileId)
                && "DAE".equalsIgnoreCase(AppConfig.role(this, profileId));
    }

    private String mockRouteProfile() {
        String saved = AppConfig.prefs(this).getString(MOCK_ROUTE_PROFILE_KEY, "");
        if (isDaeProfile(saved)) return saved;
        String[] ids = AppConfig.profileIds(this);
        for (String id : ids) {
            if (isDaeProfile(id)) {
                AppConfig.prefs(this).edit().putString(MOCK_ROUTE_PROFILE_KEY, id).commit();
                return id;
            }
        }
        return "";
    }

    private void showMockActivationDialog() {
        LinearLayout content = verticalContainer();
        content.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView explanation = help("MOCK est le compte propriétaire national, au-dessus des 10 régions. "
                + "Il n'est ni DAE, ni DSM, ni PoS et ne possède aucune SIM. Son code propriétaire reste local : "
                + "il n'est jamais envoyé à Cloudflare.");
        EditText code = field("Code propriétaire MOCK", "", true);
        TextView feedback = help("Après activation, MOCK pourra agréger les DAE appairés sur ce téléphone et choisir une route DAE/PoS. "
                + "Les transactions Blue directes resteront interdites dans MOCK.");
        content.addView(explanation);
        content.addView(code);
        content.addView(feedback);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Activer le compte MOCK propriétaire")
                .setView(content)
                .setPositiveButton("ACTIVER", null)
                .setNegativeButton("Annuler", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String provided = code.getText().toString().trim();
                    if (!mockOwnerCodeMatches(provided)) {
                        code.setError("Code propriétaire incorrect.");
                        feedback.setText("Activation refusée. Aucun droit réseau n'a été modifié.");
                        return;
                    }
                    AppConfig.prefs(this).edit()
                            .putBoolean(MOCK_OWNER_ENABLED_KEY, true)
                            .putBoolean(MOCK_WORKSPACE_KEY, true)
                            .commit();
                    mockRouteProfile();
                    code.setText("");
                    dialog.dismiss();
                    Toast.makeText(this, "Compte MOCK propriétaire activé sur ce téléphone.", Toast.LENGTH_LONG).show();
                    recreate();
                }));
        dialog.show();
    }

    private boolean mockOwnerCodeMatches(String value) {
        if (value == null || value.length() < 32) return false;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] actual = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            byte[] expected = hexBytes(MOCK_OWNER_CODE_SHA256);
            return MessageDigest.isEqual(actual, expected);
        } catch (Exception ignored) {
            return false;
        }
    }

    private static byte[] hexBytes(String value) {
        byte[] result = new byte[value.length() / 2];
        for (int i = 0; i < result.length; i++) {
            int high = Character.digit(value.charAt(i * 2), 16);
            int low = Character.digit(value.charAt(i * 2 + 1), 16);
            result[i] = (byte) ((high << 4) | low);
        }
        return result;
    }

    private JSONObject mockNationalSnapshot() throws Exception {
        if (!isMockWorkspaceActive()) throw new SecurityException("Compte MOCK propriétaire requis.");
        JSONObject result = new JSONObject();
        result.put("_action", "mock_national_snapshot");
        result.put("owner_scope", "NATIONAL_10_REGIONS");
        JSONArray regions = new JSONArray();
        for (int i = 0; i < MOCK_REGION_CODES.length; i++) {
            JSONObject region = new JSONObject();
            region.put("code", MOCK_REGION_CODES[i]);
            region.put("name", MOCK_REGION_NAMES[i]);
            region.put("paired", false);
            regions.put(region);
        }
        JSONArray networks = new JSONArray();
        String selectedRoute = mockRouteProfile();
        int daeProfiles = 0;
        int reachable = 0;
        String[] ids = AppConfig.profileIds(this);
        for (String id : ids) {
            if (!isDaeProfile(id)) continue;
            daeProfiles += 1;
            String node = AppConfig.nodeCode(this, id);
            String regionCode = node != null && node.length() >= 2 ? node.substring(0, 2).toUpperCase(Locale.ROOT) : "";
            for (int r = 0; r < regions.length(); r++) {
                JSONObject region = regions.optJSONObject(r);
                if (region != null && regionCode.equals(region.optString("code"))) region.put("paired", true);
            }
            JSONObject network = new JSONObject();
            network.put("profile_id", id);
            network.put("node_code", node);
            network.put("region_code", regionCode);
            network.put("selected", id.equals(selectedRoute));
            try {
                JSONObject dashboard = ApiClient.forProfile(this, id).dashboard();
                network.put("reachable", true);
                network.put("generated_at", dashboard.optString("generated_at", ""));
                JSONArray nodes = dashboard.optJSONArray("nodes");
                network.put("nodes", nodes == null ? new JSONArray() : nodes);
                reachable += 1;
            } catch (Exception error) {
                network.put("reachable", false);
                network.put("error", readable(error));
                network.put("nodes", new JSONArray());
            }
            networks.put(network);
        }
        result.put("regions", regions);
        result.put("networks", networks);
        result.put("paired_dae_profiles", daeProfiles);
        result.put("reachable_dae_profiles", reachable);
        result.put("selected_route_profile_id", selectedRoute);
        result.put("selected_route_node_code", selectedRoute.isEmpty() ? "" : AppConfig.nodeCode(this, selectedRoute));
        result.put("routing_rule", "Chaque action réelle utilise le jeton du DAE sélectionné; MOCK ne contourne jamais les droits du Worker.");
        return result;
    }

    private boolean mockDirectNetworkBlocked() {
        return isMockWorkspaceActive();
    }

    private void showAccountManager() {
        String[] realLabels = AppConfig.profileLabels(this);
        String[] realIds = AppConfig.profileIds(this);
        final List<String> labels = new ArrayList<>();
        final List<String> ids = new ArrayList<>();
        for (int i = 0; i < realIds.length; i++) {
            labels.add(realLabels[i]);
            ids.add(realIds[i]);
        }
        boolean mockKnown = SecureOwnerStore.has(this, "MOCK_OWNER") || mockSessionAuthorized;
        boolean adminKnown = SecureOwnerStore.has(this, "OWNER_ADMIN") || adminSessionAuthorized;
        if (mockKnown) {
            labels.add("MOCK • PROPRIÉTAIRE • " + ((mockSessionAuthorized && !ownerSessionExpired())
                    ? ui("SESSION ACTIVE", "SESSION ACTIVE") : ui("VERROUILLÉ", "LOCKED")));
            ids.add(MOCK_PROFILE_ID);
        }
        if (adminKnown) {
            labels.add("ADMIN • PROPRIÉTAIRE • " + ((adminSessionAuthorized && !ownerSessionExpired())
                    ? ui("SESSION ACTIVE", "SESSION ACTIVE") : ui("VERROUILLÉ", "LOCKED")));
            ids.add(ADMIN_PROFILE_ID);
        }
        final boolean leavingOwnerWorkspace = isMockWorkspaceActive()
                || AppConfig.prefs(this).getBoolean(OWNER_ADMIN_WORKSPACE_KEY, false);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(ui("Tous les comptes B.I.R.", "All B.I.R. accounts"))
                .setItems(labels.toArray(new String[0]), (ignored, index) -> {
                    if (index < 0 || index >= ids.size()) return;
                    String selected = ids.get(index);
                    if (MOCK_PROFILE_ID.equals(selected)) {
                        openOwnerVirtualAccount("MOCK_OWNER");
                        return;
                    }
                    if (ADMIN_PROFILE_ID.equals(selected)) {
                        openOwnerVirtualAccount("OWNER_ADMIN");
                        return;
                    }
                    // Leaving an owner workspace does NOT destroy its 30-minute authenticated
                    // session. This makes DAE/DSM/PoS <-> MOCK/ADMIN switching immediate while
                    // inactivity still forces the code again.
                    AppConfig.prefs(this).edit()
                            .putBoolean(MOCK_WORKSPACE_KEY, false)
                            .putBoolean(OWNER_ADMIN_WORKSPACE_KEY, false)
                            .remove(MOCK_RETURN_PROFILE_KEY)
                            .remove(OWNER_ADMIN_RETURN_PROFILE_KEY).commit();
                    if (!selected.equals(AppConfig.profileId(this))) AppConfig.activateProfile(this, selected);
                    if (mockSessionAuthorized || adminSessionAuthorized || superAdminSessionAuthorized) touchOwnerSession();
                    recreate();
                })
                .setPositiveButton(ui("Ajouter / Ouvrir", "Add / Open"), null)
                .setNeutralButton(ui("Supprimer l’actif", "Delete active"), null)
                .setNegativeButton(ui("Fermer", "Close"), null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                dialog.dismiss();
                showPairingScreen(true);
            });
            if (leavingOwnerWorkspace) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
            } else {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                    if (!canModifyActiveProfile()) return;
                    new AlertDialog.Builder(this)
                            .setTitle(ui("Supprimer ", "Delete ") + AppConfig.nodeCode(this) + " ?")
                            .setMessage(ui("Le Robot sera arrêté puis le compte et son PIN chiffré seront retirés de ce téléphone.",
                                    "The Robot will be stopped, then the account and encrypted PIN will be removed from this phone."))
                            .setPositiveButton(ui("SUPPRIMER", "DELETE"), (confirm, which) -> deleteActiveProfileSafely())
                            .setNegativeButton(ui("Annuler", "Cancel"), null)
                            .show();
                });
            }
        });
        dialog.show();
    }

    private void openOwnerVirtualAccount(String kind) {
        boolean mock = "MOCK_OWNER".equals(kind);
        boolean authorized = mock ? mockSessionAuthorized : adminSessionAuthorized;
        if (authorized && !ownerSessionExpired()) {
            String returnProfile = AppConfig.profileId(this);
            AppConfig.prefs(this).edit()
                    .putString(mock ? MOCK_RETURN_PROFILE_KEY : OWNER_ADMIN_RETURN_PROFILE_KEY, returnProfile)
                    .putBoolean(MOCK_WORKSPACE_KEY, mock)
                    .putBoolean(OWNER_ADMIN_WORKSPACE_KEY, !mock).commit();
            touchOwnerSession();
            recreate();
            return;
        }
        LinearLayout content = verticalContainer();
        content.setPadding(dp(16), dp(8), dp(16), dp(8));
        EditText code = field(mock ? ui("Code privé MOCK", "Private MOCK code")
                : ui("Code privé ADMIN / SUPER-ADMIN propriétaire", "Private owner ADMIN / SUPER-ADMIN code"), "", true);
        TextView feedback = help(ui("Session propriétaire verrouillée. Le code est requis après 30 minutes d’inactivité.",
                "Owner session is locked. The code is required after 30 minutes of inactivity."));
        content.addView(feedback);
        content.addView(code);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(mock ? ui("Ouvrir MOCK", "Open MOCK") : ui("Ouvrir ADMIN", "Open ADMIN"))
                .setView(content)
                .setPositiveButton(ui("OUVRIR", "OPEN"), null)
                .setNegativeButton(ui("Annuler", "Cancel"), null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String value = code.getText().toString().trim();
                    if (mock) openMockFromPairing(value, feedback);
                    else openOwnerAdminFromPairing(value, feedback);
                    code.setText("");
                    if ((mock && mockSessionAuthorized) || (!mock && adminSessionAuthorized)) dialog.dismiss();
                }));
        dialog.show();
    }

    private void showSimSlotChooser() {
        String[] slots = SimCallManager.slotLabels(this);
        int[] selected = {Math.min(AppConfig.simSlot(this), slots.length - 1)};
        new AlertDialog.Builder(this)
                .setTitle("SIM utilisée par " + AppConfig.nodeCode(this))
                .setSingleChoiceItems(slots, selected[0], (dialog, which) -> selected[0] = which)
                .setPositiveButton("ENREGISTRER", (dialog, which) -> {
                    if (!canModifyActiveProfile()) return;
                    AppConfig.updateActiveSimSlot(this, selected[0]);
                    confirmAndBindCurrentSim();
                    refreshNativeStatus();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private boolean canModifyActiveProfile() {
        if (PendingCommandStore.get(this, AppConfig.profileId(this)) != null) {
            toast("Ce compte exécute une commande : attendez sa fin avant de le modifier.");
            return false;
        }
        return true;
    }

    private boolean isActiveUssdForCurrentProfile() {
        JSONObject pending = PendingCommandStore.get(this, AppConfig.profileId(this));
        if (pending == null) return false;
        String state = pending.optString("local_state", PendingCommandStore.LEASED);
        return !PendingCommandStore.REPORT_PENDING.equals(state);
    }

    private void deleteActiveProfileSafely() {
        final String profileId = AppConfig.profileId(this);
        if (profileId.isEmpty()) return;
        AppConfig.setRobotEnabled(this, profileId, false);
        RobotService.stop(this, profileId);
        toast("Arrêt du Robot et suppression du compte…");
        new Thread(() -> {
            try {
                ApiClient.forProfile(this, profileId).heartbeat();
            } catch (Exception ignored) {
                // La suppression locale reste possible hors réseau. La reprise par preuve de la
                // même SIM physique neutralisera ensuite cet éventuel propriétaire fantôme.
            }
            runOnUiThread(() -> {
                AppConfig.removeActiveProfile(this);
                recreate();
            });
        }).start();
    }

    private void showModeSwitcher() {
        if (isActiveUssdForCurrentProfile()) {
            toast("Une transaction est en cours sur ce compte. Attendez sa fin avant de changer de mode.");
            return;
        }
        final String targetMode = AppConfig.isRobotMode(this) ? "REMOTE" : "ROBOT";
        if ("REMOTE".equals(targetMode)) {
            new AlertDialog.Builder(this)
                    .setTitle("Passer en mode Remote ?")
                    .setMessage("Ce compte cessera de recevoir les commandes USSD, mais les autres Robots du téléphone resteront actifs.")
                    .setPositiveButton("PASSER EN REMOTE", (dialog, which) ->
                            changeActiveMode("REMOTE"))
                    .setNegativeButton("Annuler", null)
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Entrer dans le hall Robot ?")
                .setMessage("Le compte passera dans l’espace Robot sans démarrer. Son PIN Blue doit déjà être conservé localement; B.I.R. le demandera maintenant s’il manque. Dans ☰ GÉRER, accordez ensuite les autorisations, choisissez le slot, liez la SIM physique puis touchez DÉMARRER ROBOT.")
                .setPositiveButton("ENTRER DANS LE HALL ROBOT", (dialog, which) ->
                        requirePinThenEnterRobot())
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void requirePinThenEnterRobot() {
        String profileId = AppConfig.profileId(this);
        if (SecurePinStore.hasPin(this, profileId)) {
            changeActiveMode("ROBOT");
            return;
        }
        LinearLayout content = verticalContainer();
        content.setPadding(dp(18), dp(8), dp(18), dp(4));
        content.addView(help("Ce compte Remote ancien ne possède pas encore de PIN local. "
                + "Enregistrez-le avant d’activer les capacités Robot."));
        EditText pin = field("PIN Blue obligatoire — 4 chiffres", "", true);
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        CheckBox reveal = new CheckBox(this);
        reveal.setText("Afficher le PIN pendant la saisie");
        reveal.setTextColor(Color.DKGRAY);
        reveal.setOnCheckedChangeListener((control, checked) -> {
            pin.setInputType(InputType.TYPE_CLASS_NUMBER | (checked
                    ? InputType.TYPE_NUMBER_VARIATION_NORMAL
                    : InputType.TYPE_NUMBER_VARIATION_PASSWORD));
            pin.setSelection(pin.length());
        });
        content.addView(pin);
        content.addView(reveal);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("PIN Blue — " + AppConfig.officialNodeCode(this))
                .setView(content)
                .setPositiveButton("ENREGISTRER ET CONTINUER", null)
                .setNegativeButton("Annuler", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    try {
                        SecurePinStore.save(this, profileId, pin.getText().toString().trim());
                        pin.setText("");
                        dialog.dismiss();
                        changeActiveMode("ROBOT");
                    } catch (Exception error) {
                        pin.setError(readable(error));
                        pin.requestFocus();
                    }
                }));
        dialog.show();
    }

    private void showPairingRepairDialog() {
        if (isActiveUssdForCurrentProfile()) {
            toast("Attendez la fin de la transaction avant de réparer l’appairage.");
            return;
        }
        LinearLayout content = verticalContainer();
        content.setPadding(dp(16), dp(8), dp(16), dp(8));
        EditText apiUrl = field("Adresse du serveur Blue Magic", AppConfig.apiUrl(this), false);
        String savedSecret = "";
        try {
            savedSecret = SecurePairingStore.read(this);
        } catch (Exception ignored) {
        }
        EditText pairingSecret = field("Secret d’appairage", savedSecret, true);
        CheckBox reveal = new CheckBox(this);
        reveal.setText("Afficher le secret d’appairage");
        reveal.setTextColor(Color.WHITE);
        reveal.setOnCheckedChangeListener((button, checked) -> {
            pairingSecret.setInputType(InputType.TYPE_CLASS_TEXT | (checked
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            pairingSecret.setSelection(pairingSecret.length());
        });
        TextView feedback = help("Cette réparation conserve le PIN, la SIM, le mode et les autres comptes. Elle remplace seulement l’adresse et le jeton de ce compte.");
        content.addView(apiUrl);
        content.addView(pairingSecret);
        content.addView(reveal);
        content.addView(feedback);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Appairage de " + AppConfig.nodeCode(this))
                .setView(content)
                .setPositiveButton("RÉPARER", null)
                .setNegativeButton("Annuler", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String endpoint = AppConfig.normalizeApiUrl(apiUrl.getText().toString());
                    String secret = pairingSecret.getText().toString();
                    if (!endpoint.toLowerCase().startsWith("https://") || secret.length() < 24) {
                        feedback.setText("Vérifiez l’adresse HTTPS et le secret d’appairage.");
                        return;
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    feedback.setText("Vérification et renouvellement du jeton…");
                    new Thread(() -> {
                        try {
                            JSONObject payload = new JSONObject();
                            payload.put("node_code", AppConfig.nodeCode(this));
                            payload.put("phone_number", AppConfig.phoneNumber(this));
                            payload.put("parent_node_code", AppConfig.parentNode(this));
                            payload.put("role", AppConfig.role(this));
                            payload.put("mode", AppConfig.mode(this));
                            payload.put("pairing_secret", secret);
                            payload.put("device_name", Build.MANUFACTURER + " " + Build.MODEL);
                            String profileId = AppConfig.profileId(this);
                            payload.put("replace_device_id", AppConfig.serverDeviceId(this, profileId));
                            SimIdentityManager.Verification sim =
                                    SimIdentityManager.verify(this, profileId);
                            payload.put("repair_sim_verified", sim.valid);
                            payload.put("repair_sim_fingerprint", sim.attestation());
                            payload.put("repair_robot_enabled", AppConfig.robotEnabled(this, profileId));
                            payload.put("sim_slot", Math.max(0, AppConfig.simSlot(this, profileId)));
                            JSONObject data = new ApiClient(this, endpoint, "").pair(payload);
                            String token = data.optString("device_token", "");
                            String serverDeviceId = data.optString("device_id", "");
                            String canonicalNode = data.optString("node_code", AppConfig.nodeCode(this));
                            if (!AppConfig.repairActivePairing(this, serverDeviceId, token,
                                    canonicalNode, endpoint)) {
                                throw new IllegalStateException("Impossible d’enregistrer le nouveau jeton.");
                            }
                            AppConfig.updateOfficialIdentity(this, profileId,
                                    data.optString("official_node_code", canonicalNode),
                                    data.optString("official_parent_node_code", AppConfig.parentNode(this, profileId)));
                            SecurePairingStore.save(this, secret);
                            runOnUiThread(() -> {
                                dialog.dismiss();
                                Toast.makeText(this, "Appairage réparé sans supprimer le compte.", Toast.LENGTH_LONG).show();
                                recreate();
                            });
                        } catch (Exception error) {
                            runOnUiThread(() -> {
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                feedback.setText("Échec : " + readable(error));
                            });
                        }
                    }).start();
                }));
        dialog.show();
    }

    private void changeActiveMode(String mode) {
        toast("Changement de mode en cours…");
        new Thread(() -> {
            try {
                if ("REMOTE".equals(mode)) {
                    updateDeviceModeCompat(mode);
                    AppConfig.setRobotEnabled(this, false);
                    AppConfig.updateActiveMode(this, mode);
                    RobotService.stop(this);
                } else {
                    // Entrer dans le hall Robot ne donne aucun droit d'exécution. L'élection ne
                    // se fera qu'après autorisations, liaison de la SIM et pression sur DÉMARRER.
                    updateDeviceModeCompat(mode);
                    AppConfig.setRobotEnabled(this, false);
                    if (!AppConfig.updateActiveMode(this, mode)) {
                        throw new IllegalStateException("Le profil local n’a pas pu être enregistré.");
                    }
                }
                runOnUiThread(() -> {
                    Toast.makeText(this, "ROBOT".equals(mode)
                                    ? "Hall Robot ouvert. Configurez les autorisations et liez la SIM avant de démarrer."
                                    : "Mode Remote activé sur ce compte.",
                            Toast.LENGTH_LONG).show();
                    recreate();
                });
            } catch (Exception error) {
                if ("ROBOT".equals(mode)) AppConfig.setRobotEnabled(this, false);
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle("ROBOT".equals(mode) ? "Hall Robot indisponible" : "Changement refusé")
                        .setMessage(readable(error))
                        .setPositiveButton("COMPRIS", null)
                        .show());
            }
        }).start();
    }

    private void updateDeviceModeCompat(String mode) throws Exception {
        try {
            new ApiClient(this).updateDeviceMode(mode);
            return;
        } catch (ApiClient.ApiException error) {
            if (!"UNKNOWN_ACTION".equals(error.code) && !"AUTH_INVALID".equals(error.code)) throw error;
        }

        String secret = SecurePairingStore.read(this);
        if (secret.length() < 24) {
            throw new IllegalStateException("Le Worker est ancien. Ouvrez « Vérifier / réparer l’appairage » et saisissez le secret.");
        }
        JSONObject payload = new JSONObject();
        payload.put("node_code", AppConfig.nodeCode(this));
        payload.put("phone_number", AppConfig.phoneNumber(this));
        payload.put("parent_node_code", AppConfig.parentNode(this));
        payload.put("role", AppConfig.role(this));
        payload.put("mode", mode);
        payload.put("pairing_secret", secret);
        payload.put("device_name", Build.MANUFACTURER + " " + Build.MODEL);
        String profileId = AppConfig.profileId(this);
        payload.put("replace_device_id", AppConfig.serverDeviceId(this, profileId));
        SimIdentityManager.Verification sim = SimIdentityManager.verify(this, profileId);
        payload.put("repair_sim_verified", sim.valid);
        payload.put("repair_sim_fingerprint", sim.attestation());
        payload.put("repair_robot_enabled", AppConfig.robotEnabled(this, profileId));
        payload.put("sim_slot", Math.max(0, AppConfig.simSlot(this, profileId)));
        JSONObject data = new ApiClient(this, AppConfig.apiUrl(this), "").pair(payload);
        if (!AppConfig.repairActivePairing(this, data.optString("device_id", ""),
                data.optString("device_token", ""),
                data.optString("node_code", AppConfig.nodeCode(this)), AppConfig.apiUrl(this))) {
            throw new IllegalStateException("Le nouveau mode n’a pas pu être enregistré localement.");
        }
        AppConfig.updateOfficialIdentity(this, profileId,
                data.optString("official_node_code", AppConfig.nodeCode(this)),
                data.optString("official_parent_node_code", AppConfig.parentNode(this)));
    }

    private void showPendingOperations() {
        String[] allIds = AppConfig.profileIds(this);
        String[] allLabels = AppConfig.profileLabels(this);
        List<String> ids = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < allIds.length; i++) {
            JSONObject pending = PendingCommandStore.get(this, allIds[i]);
            if (pending == null) continue;
            ids.add(allIds[i]);
            String state = pending.optString("local_state", PendingCommandStore.LEASED);
            String publicId = pending.optString("public_id", "");
            labels.add(allLabels[i] + "\n" + state + (publicId.isEmpty() ? "" : " • " + publicId));
        }
        if (ids.isEmpty()) {
            toast("Aucune opération locale ne bloque ce téléphone.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Opérations locales à libérer")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    String profileId = ids.get(which);
                    JSONObject pending = PendingCommandStore.get(this, profileId);
                    String state = pending == null ? "" : pending.optString("local_state", "");
                    new AlertDialog.Builder(this)
                            .setTitle("Libérer cette file ?")
                            .setMessage(PendingCommandStore.REPORT_PENDING.equals(state)
                                    ? "Une synchronisation immédiate sera tentée, mais la preuve locale sera conservée si le serveur ne répond pas. Cet état ne bloque plus les autres SIM."
                                    : "La fenêtre USSD sera fermée si possible. Si la composition a déjà commencé, l’opération sera classée À VÉRIFIER pour éviter toute répétition.")
                            .setPositiveButton("LIBÉRER", (confirm, button) -> {
                                RobotService.cancelPending(this, profileId);
                                toast("Annulation demandée pour cette SIM. Les autres files restent actives.");
                            })
                            .setNegativeButton("Garder", null)
                            .show();
                })
                .setNegativeButton("Fermer", null)
                .show();
    }

    private void prepareRobotPermissions() {
        requestCorePermissions();
        if (!BlueAccessibilityService.isEnabled(this)) {
            toast("Dans Accessibilité : touchez Blue Magic, puis activez « Utiliser le service ».");
            openAccessibilitySettings();
            return;
        }
        try {
            toast("Dans Batterie : ouvrez Blue Magic et choisissez « Sans restriction » si ce choix existe.");
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Exception ignored) {
            toast("Ouvrez Batterie > Blue Magic > Sans restriction.");
        }
    }

    private void requestCorePermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE,
                    Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS,
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.POST_NOTIFICATIONS}, REQUEST_CORE_PERMISSIONS);
        } else if (Build.VERSION.SDK_INT >= 26) {
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE,
                    Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS,
                    Manifest.permission.RECEIVE_SMS}, REQUEST_CORE_PERMISSIONS);
        } else {
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE,
                    Manifest.permission.READ_PHONE_STATE, Manifest.permission.RECEIVE_SMS}, REQUEST_CORE_PERMISSIONS);
        }
    }

    private boolean startRobotSafely() {
        if (robotStartInProgress) {
            toast("Vérification du Robot déjà en cours…");
            return false;
        }
        requestCorePermissions();
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            toast("Accordez Téléphone et État du téléphone, puis touchez de nouveau DÉMARRER ROBOT.");
            return false;
        }
        SimIdentityManager.Verification sim = SimIdentityManager.verify(this, AppConfig.profileId(this));
        if (!sim.valid) {
            AppConfig.setRobotEnabled(this, false);
            if (SimIdentityManager.BINDING_REQUIRED.equals(sim.code)
                    || SimIdentityManager.SIM_CHANGED.equals(sim.code)) {
                confirmAndBindCurrentSim();
            } else {
                toast("Robot refusé : " + sim.message);
            }
            refreshNativeStatus();
            return false;
        }
        AppConfig.setRobotEnabled(this, true);
        robotStartInProgress = true;
        refreshNativeStatus();
        new Thread(() -> {
            try {
                new ApiClient(this).heartbeat(true);
                RobotService.start(this);
                robotStartInProgress = false;
                runOnUiThread(() -> {
                    if (!BlueAccessibilityService.isEnabled(this)) {
                        toast("Robot démarré pour TEST_NUMBER. Activez l’Accessibilité avant tout achat ou vente.");
                    } else {
                        toast("Robot démarré sur la SIM vérifiée de ce téléphone.");
                    }
                    refreshNativeStatus();
                });
            } catch (Exception error) {
                AppConfig.setRobotEnabled(this, false);
                robotStartInProgress = false;
                runOnUiThread(() -> {
                    refreshNativeStatus();
                    if (error instanceof ApiClient.ApiException
                            && "ROBOT_ALREADY_ACTIVE".equals(((ApiClient.ApiException) error).code)) {
                        offerVerifiedSimTakeover(sim);
                        return;
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Robot non démarré")
                            .setMessage(readable(error))
                            .setPositiveButton("COMPRIS", null)
                            .show();
                });
            }
        }).start();
        return true;
    }

    private void offerVerifiedSimTakeover(SimIdentityManager.Verification expectedSim) {
        new AlertDialog.Builder(this)
                .setTitle("Robot existant ou fantôme")
                .setMessage("Un autre appareil est encore enregistré comme Robot de ce compte. Si la SIM officielle est physiquement dans ce téléphone et dans le slot choisi, Blue Magic peut la vérifier de nouveau, arrêter uniquement l’ancien Robot lié à cette même SIM, puis démarrer celui-ci. Si la vérification échoue, rien ne sera remplacé.")
                .setPositiveButton("VÉRIFIER LA SIM ET REMPLACER", (dialog, which) ->
                        replaceRobotWithVerifiedSim(expectedSim))
                .setNegativeButton("GARDER L’ANCIEN ROBOT", null)
                .show();
    }

    private void replaceRobotWithVerifiedSim(SimIdentityManager.Verification expectedSim) {
        final String profileId = AppConfig.profileId(this);
        final SimIdentityManager.Verification current =
                SimIdentityManager.verify(this, profileId);
        if (!current.valid || !current.attestation().equals(expectedSim.attestation())) {
            AppConfig.setRobotEnabled(this, false);
            toast("Remplacement refusé : la SIM physique ou le slot ne correspond plus à ce compte.");
            refreshNativeStatus();
            return;
        }
        robotStartInProgress = true;
        toast("Preuve de la SIM confirmée. Remplacement du Robot fantôme…");
        new Thread(() -> {
            try {
                new ApiClient(this).activateRobot(current, AppConfig.simSlot(this), true);
                AppConfig.setRobotEnabled(this, true);
                RobotService.start(this);
                robotStartInProgress = false;
                runOnUiThread(() -> {
                    toast("Ancien Robot de cette SIM arrêté. Ce téléphone est maintenant le Robot actif.");
                    refreshNativeStatus();
                });
            } catch (Exception error) {
                AppConfig.setRobotEnabled(this, false);
                robotStartInProgress = false;
                runOnUiThread(() -> {
                    refreshNativeStatus();
                    new AlertDialog.Builder(this)
                            .setTitle("Remplacement refusé")
                            .setMessage(readable(error))
                            .setPositiveButton("COMPRIS", null)
                            .show();
                });
            }
        }).start();
    }

    private void confirmAndBindCurrentSim() {
        requestCorePermissions();
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            toast("Accordez État du téléphone, puis recommencez la vérification SIM.");
            return;
        }
        String profileId = AppConfig.profileId(this);
        SimIdentityManager.Verification current = SimIdentityManager.verify(this, profileId);
        if (current.valid) {
            AppConfig.clearCallRoute(this, profileId);
            toast("SIM vérifiée pour " + AppConfig.nodeCode(this)
                    + " dans le slot " + (AppConfig.simSlot(this) + 1)
                    + ". La route Téléphone sera résolue au moment de l’USSD.");
            refreshNativeStatus();
            return;
        }
        if (!SimIdentityManager.BINDING_REQUIRED.equals(current.code)
                && !SimIdentityManager.SIM_CHANGED.equals(current.code)) {
            AppConfig.setRobotEnabled(this, false);
            toast("Liaison refusée : " + current.message);
            refreshNativeStatus();
            return;
        }

        String message = "Vérifiez physiquement :\n\nCompte : " + AppConfig.nodeCode(this)
                + "\nNuméro Blue : " + AppConfig.phoneNumber(this)
                + "\nEmplacement : SIM " + (AppConfig.simSlot(this) + 1)
                + (current.carrier.isEmpty() ? "" : "\nSIM détectée : " + current.carrier)
                + "\n\nEn confirmant, ce Robot refusera ensuite toute autre SIM dans ce slot.";
        new AlertDialog.Builder(this)
                .setTitle("Lier cette SIM au Robot ?")
                .setMessage(message)
                .setPositiveButton("J’AI VÉRIFIÉ — LIER", (dialog, which) -> {
                    SimIdentityManager.Verification bound =
                            SimIdentityManager.bindSelectedSim(this, profileId);
                    if (!bound.valid) {
                        AppConfig.setRobotEnabled(this, false);
                        toast("Liaison refusée : " + bound.message);
                        refreshNativeStatus();
                        return;
                    }
                    AppConfig.clearCallRoute(this, profileId);
                    toast("SIM liée avec succès. Vous pouvez démarrer le Robot.");
                    refreshNativeStatus();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void openAccessibilitySettings() {
        toast("Cherchez Blue Magic, ouvrez-le, puis activez « Utiliser le service ».");
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void refreshNativeStatus() {
        if (nativeStatus == null) return;
        boolean robotMode = AppConfig.isRobotMode(this);
        if (!robotMode) {
            // A Remote is a control terminal. SIM verification and Accessibility are Robot-only
            // requirements and showing them here was both confusing and wasteful on short screens.
            nativeStatus.setText(AppConfig.officialNodeCode(this)
                    + " • REMOTE • Télécommande prête"
                    + (AppConfig.profileCount(this) > 1
                    ? " • " + AppConfig.profileCount(this) + " comptes sur ce téléphone" : ""));
            nativeStatus.setTextColor(CYAN);
            return;
        }

        String profileId = AppConfig.profileId(this);
        SimIdentityManager.Verification sim = SimIdentityManager.verify(this, profileId);
        boolean robotEnabled = AppConfig.robotEnabled(this);
        boolean accessibility = BlueAccessibilityService.isEnabled(this);
        boolean accessibilityConnected = BlueAccessibilityService.isConnected();
        if (robotEnabled && !sim.valid) {
            AppConfig.setRobotEnabled(this, false);
            RobotService.stop(this);
            robotEnabled = false;
        }

        StringBuilder status = new StringBuilder();
        status.append(AppConfig.officialNodeCode(this))
                .append(" • ROBOT • SIM ").append(AppConfig.simSlot(this) + 1)
                .append(sim.valid ? " VÉRIFIÉE" : " BLOQUÉE")
                .append(" • ").append(robotEnabled ? "ACTIF" : "ARRÊTÉ");
        int activeCount = AppConfig.enabledRobotCount(this);
        if (activeCount > 1) status.append(" • ").append(activeCount).append(" Robots locaux");

        if (sim != null && !sim.valid) {
            status.append("\n⛔ ").append(sim.message);
        } else if (AppConfig.pinBlocked(this)) {
            status.append("\n⛔ PIN BLOQUÉ : corriger avant toute nouvelle transaction");
        } else if (robotEnabled && !accessibility) {
            status.append("\n⚠ Accessibilité à activer avant achat/vente • désactivée par Android • Robot conservé • file conservée • TEST_NUMBER reste direct");
        } else if (robotEnabled && !accessibilityConnected) {
            status.append("\n↻ Accessibilité autorisée mais service en reconnexion • reprise automatique");
        } else if (robotEnabled && DeviceLockState.isSecurelyLocked(this)) {
            status.append("\n🔒 Écran sécurisé : déverrouillage humain requis avant USSD");
        } else if (robotEnabled && DeviceLockState.isInsecurelyLocked(this)) {
            status.append("\n✨ Verrou simple : assistance ponctuelle uniquement si une commande arrive");
        }

        nativeStatus.setText(status.toString());
        nativeStatus.setTextColor((!sim.valid || AppConfig.pinBlocked(this)
                || (robotEnabled && (!accessibility || !accessibilityConnected))) ? GOLD : CYAN);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (expireOwnerSessionIfIdle()) {
            recreate();
            return;
        }
        applyRobotWindowPolicy();
        RobotService.pollAdministrativeControls(this);
        if (AppConfig.anyRobotEnabled(this) || AppConfig.anyRemoteProfile(this)) {
            View root = webView == null ? nativeStatus : webView;
            if (root != null) root.postDelayed(() -> RobotService.startEnabled(this), 250L);
        }
        refreshNativeStatus();
    }

    private void applyRobotWindowPolicy() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(false);
            setTurnScreenOn(false);
        }
    }

    @Override
    protected void onDestroy() {
        disposeWebView();
        super.onDestroy();
    }

    private void disposeWebView() {
        if (webView == null) return;
        webView.removeJavascriptInterface("AndroidBridge");
        webView.stopLoading();
        webView.destroy();
        webView = null;
    }

    public final class NativeBridge {
        @JavascriptInterface
        public void openOfficialGroup(String link) {
            if (link == null || !link.matches("https://chat[.]whatsapp[.]com/[A-Za-z0-9_-]{16,40}")) return;
            runOnUiThread(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); }
                catch (RuntimeException unavailable) { toast("WhatsApp / navigateur indisponible"); }
            });
        }

        @JavascriptInterface
        public String getConfiguration() {
            try {
                JSONObject value = new JSONObject();
                value.put("node_code", AppConfig.nodeCode(MainActivity.this));
                value.put("official_node_code", AppConfig.officialNodeCode(MainActivity.this));
                value.put("phone_number", AppConfig.phoneNumber(MainActivity.this));
                value.put("profile_id", AppConfig.profileId(MainActivity.this));
                value.put("role", AppConfig.role(MainActivity.this));
                value.put("parent_node_code", AppConfig.parentNode(MainActivity.this));
                value.put("official_parent_node_code", AppConfig.officialParentNode(MainActivity.this));
                value.put("mode", AppConfig.displayMode(AppConfig.mode(MainActivity.this)));
                value.put("sim_slot", AppConfig.simSlot(MainActivity.this));
                value.put("robot_enabled", AppConfig.robotEnabled(MainActivity.this));
                value.put("pin_blocked", AppConfig.pinBlocked(MainActivity.this));
                value.put("accessibility_enabled", BlueAccessibilityService.isEnabled(MainActivity.this));
                value.put("accessibility_connected", BlueAccessibilityService.isConnected());
                value.put("pin_configured", SecurePinStore.hasPin(MainActivity.this,
                        AppConfig.profileId(MainActivity.this)));
                SimIdentityManager.Verification sim = AppConfig.isRobotMode(MainActivity.this)
                        ? SimIdentityManager.verify(MainActivity.this,
                        AppConfig.profileId(MainActivity.this)) : null;
                value.put("sim_verified", sim == null || sim.valid);
                value.put("sim_status", sim == null ? "NOT_REQUIRED" : sim.code);
                value.put("owner_admin_workspace", isOwnerAdminWorkspaceActive() || isSuperAdminWorkspaceActive());
                value.put("super_admin_workspace", isSuperAdminWorkspaceActive());
                value.put("mock_owner_server_entitled", SecureOwnerStore.has(MainActivity.this, "MOCK_OWNER"));
                value.put("offline_pending_events", LocalEventStore.pendingCount(MainActivity.this));
                value.put("relay_permissions", BirRelayManager.permissionsReady(MainActivity.this));
                value.put("robot_offline_capable", AppConfig.isRobotMode(MainActivity.this));
                JSONObject certified = CertifiedBalanceStore.get(MainActivity.this, AppConfig.profileId(MainActivity.this));
                value.put("certified_balance", certified == null ? JSONObject.NULL : certified);
                value.put("unified_queue", ServerQueueMirrorStore.unified(MainActivity.this, AppConfig.profileId(MainActivity.this)));
                return value.toString();
            } catch (Exception ignored) {
                return "{}";
            }
        }

        @JavascriptInterface
        public String getCertifiedBalance() {
            return CertifiedBalanceStore.json(MainActivity.this, AppConfig.profileId(MainActivity.this));
        }

        @JavascriptInterface
        public String getUnifiedQueueSnapshot() {
            return ServerQueueMirrorStore.unified(MainActivity.this, AppConfig.profileId(MainActivity.this)).toString();
        }

        @JavascriptInterface
        public void refreshQueueSnapshot() {
            if (!beginViewRead("queue", 1800L)) return;
            final String profileId = AppConfig.profileId(MainActivity.this);
            new Thread(() -> {
                try {
                    JSONObject snapshot = ApiClient.forProfile(MainActivity.this, profileId).queueSnapshot();
                    ServerQueueMirrorStore.save(MainActivity.this, profileId, snapshot);
                    if (!profileId.equals(AppConfig.profileId(MainActivity.this))) return;
                    callback("onQueueSnapshot", snapshot);
                } catch (Exception error) {
                    JSONObject cached = ServerQueueMirrorStore.get(MainActivity.this, profileId);
                    if (cached != null) callback("onQueueSnapshot", cached);
                    else callbackError("onQueueSnapshot", error);
                }
            }, "BIR-QueueSnapshot-v293").start();
        }

        @JavascriptInterface
        public void previewCommand(String requestType, String targetNode, String targetPhone,
                                   String amount, String clientRequestId, String capacityCheckId,
                                   String commandArgument) {
            new Thread(() -> {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("request_type", requestType == null ? "" : requestType);
                    payload.put("target_node_code", targetNode == null ? "" : targetNode.trim().toUpperCase());
                    payload.put("target_phone", targetPhone == null ? "" : targetPhone.trim());
                    payload.put("amount", amount == null ? "" : amount.trim());
                    payload.put("client_request_id", validRequestId(clientRequestId));
                    payload.put("capacity_check_id", capacityCheckId == null ? "" : capacityCheckId.trim());
                    payload.put("transaction_id", commandArgument == null ? "" : commandArgument.trim());
                    JSONObject data;
                    if (OfflineRobotEngine.canRunHere(MainActivity.this, requestType)) {
                        data = OfflineRobotEngine.preview(MainActivity.this, requestType, targetNode, targetPhone,
                                amount, commandArgument, 0);
                    } else {
                        data = new ApiClient(MainActivity.this).previewCommand(payload);
                        OfflineDirectoryStore.ingestPreview(MainActivity.this, AppConfig.profileId(MainActivity.this), data);
                    }
                    callback("onCommandPreview", data);
                } catch (Exception error) {
                    callbackError("onCommandPreview", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void previewCommandWithCommissionRate(String requestType, String targetNode, String targetPhone,
                                                     String amount, String clientRequestId, String capacityCheckId,
                                                     String commandArgument, int commissionRateBps) {
            new Thread(() -> {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("request_type", requestType == null ? "" : requestType);
                    payload.put("target_node_code", targetNode == null ? "" : targetNode.trim().toUpperCase());
                    payload.put("target_phone", targetPhone == null ? "" : targetPhone.trim());
                    payload.put("amount", amount == null ? "" : amount.trim());
                    payload.put("client_request_id", validRequestId(clientRequestId));
                    payload.put("capacity_check_id", capacityCheckId == null ? "" : capacityCheckId.trim());
                    payload.put("transaction_id", commandArgument == null ? "" : commandArgument.trim());
                    payload.put("commission_rate_bps", commissionRateBps);
                    JSONObject data;
                    if (OfflineRobotEngine.canRunHere(MainActivity.this, requestType)) {
                        data = OfflineRobotEngine.preview(MainActivity.this, requestType, targetNode, targetPhone,
                                amount, commandArgument, commissionRateBps);
                    } else {
                        data = new ApiClient(MainActivity.this).previewCommand(payload);
                        OfflineDirectoryStore.ingestPreview(MainActivity.this, AppConfig.profileId(MainActivity.this), data);
                    }
                    callback("onCommandPreview", data);
                } catch (Exception error) { callbackError("onCommandPreview", error); }
            }).start();
        }

        @JavascriptInterface
        public void createCommand(String requestType, String targetNode, String targetPhone,
                                  String amount, String clientRequestId,
                                  String confirmationFingerprint, String capacityCheckId,
                                  String commandArgument) {
            if (mockDirectNetworkBlocked()) {
                callbackError("onCommandCreated", new SecurityException(
                        "MOCK ne crée pas d’approvisionnement ou de vente Blue directe. Utilisez un compte réseau normal; les ventes Mercenaires restent routables via le PoS choisi."));
                return;
            }
            new Thread(() -> {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("request_type", requestType == null ? "" : requestType);
                    payload.put("target_node_code", targetNode == null ? "" : targetNode.trim().toUpperCase());
                    payload.put("target_phone", targetPhone == null ? "" : targetPhone.trim());
                    payload.put("amount", amount == null ? "" : amount.trim());
                    payload.put("client_request_id", validRequestId(clientRequestId));
                    payload.put("confirmation_fingerprint", confirmationFingerprint == null
                            ? "" : confirmationFingerprint.trim().toLowerCase(Locale.ROOT));
                    payload.put("capacity_check_id", capacityCheckId == null ? "" : capacityCheckId.trim());
                    payload.put("transaction_id", commandArgument == null ? "" : commandArgument.trim());
                    JSONObject data;
                    if (OfflineRobotEngine.canRunHere(MainActivity.this, requestType)) {
                        data = OfflineRobotEngine.queue(MainActivity.this, requestType, targetNode, targetPhone, amount,
                                commandArgument, 0, confirmationFingerprint);
                    } else {
                        data = new ApiClient(MainActivity.this).createCommand(payload);
                    }
                    callback("onCommandCreated", data);
                    // Sur un téléphone qui héberge aussi le Robot, supprimer toute attente du
                    // watchdog et déclencher immédiatement un cycle après la création.
                    if (AppConfig.anyRobotEnabled(MainActivity.this)) {
                        RobotService.startEnabled(MainActivity.this);
                    }
                } catch (Exception error) {
                    callbackError("onCommandCreated", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void createCommandWithCommissionRate(String requestType, String targetNode, String targetPhone,
                                                     String amount, String clientRequestId,
                                                     String confirmationFingerprint, String capacityCheckId,
                                                     String commandArgument, int commissionRateBps) {
            if (mockDirectNetworkBlocked()) {
                callbackError("onCommandCreated", new SecurityException(
                        "MOCK ne crée pas de transaction Blue directe."));
                return;
            }
            new Thread(() -> {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("request_type", requestType == null ? "" : requestType);
                    payload.put("target_node_code", targetNode == null ? "" : targetNode.trim().toUpperCase());
                    payload.put("target_phone", targetPhone == null ? "" : targetPhone.trim());
                    payload.put("amount", amount == null ? "" : amount.trim());
                    payload.put("client_request_id", validRequestId(clientRequestId));
                    payload.put("confirmation_fingerprint", confirmationFingerprint == null ? "" : confirmationFingerprint.trim().toLowerCase(Locale.ROOT));
                    payload.put("capacity_check_id", capacityCheckId == null ? "" : capacityCheckId.trim());
                    payload.put("transaction_id", commandArgument == null ? "" : commandArgument.trim());
                    payload.put("commission_rate_bps", commissionRateBps);
                    JSONObject data;
                    if (OfflineRobotEngine.canRunHere(MainActivity.this, requestType)) {
                        data = OfflineRobotEngine.queue(MainActivity.this, requestType, targetNode, targetPhone, amount,
                                commandArgument, commissionRateBps, confirmationFingerprint);
                    } else {
                        data = new ApiClient(MainActivity.this).createCommand(payload);
                    }
                    callback("onCommandCreated", data);
                    if (AppConfig.anyRobotEnabled(MainActivity.this)) RobotService.startEnabled(MainActivity.this);
                } catch (Exception error) { callbackError("onCommandCreated", error); }
            }).start();
        }

        @JavascriptInterface
        public void synchronizeNow() {
            RobotService.forceSync(MainActivity.this);
            runOnUiThread(() -> toast("Synchronisation de tous les comptes relancée immédiatement."));
        }

        @JavascriptInterface
        public void kickSynchronization() {
            // Silent, non-financial control-plane wake used by the field self-healing layer.
            // It never creates a command and never dials USSD.
            RobotService.forceSync(MainActivity.this);
            final String profileId = AppConfig.profileId(MainActivity.this);
            if (profileId == null || profileId.isEmpty()
                    || !"REMOTE".equals(AppConfig.mode(MainActivity.this, profileId))) return;
            new Thread(() -> {
                try {
                    ApiClient.forProfile(MainActivity.this, profileId).requestForceSync("REMOTE_SYNC_STALE");
                } catch (Exception ignored) {
                    // Local recovery remains active; older Worker/migration stages stay compatible.
                }
            }, "bir-remote-sync-wake").start();
        }

        @JavascriptInterface
        public void checkPurchaseCapacity(String amount, String clientRequestId) {
            if (mockDirectNetworkBlocked()) {
                callbackError("onPurchaseCapacity", new SecurityException(
                        "Le compte MOCK ne s’approvisionne pas lui-même."));
                return;
            }
            new Thread(() -> {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("request_type", "REQUEST_SUPPLY");
                    payload.put("amount", amount == null ? "" : amount.trim());
                    payload.put("client_request_id", validRequestId(clientRequestId));
                    callback("onPurchaseCapacity", new ApiClient(MainActivity.this)
                            .checkPurchaseCapacity(payload));
                    if (AppConfig.anyRobotEnabled(MainActivity.this)) {
                        RobotService.startEnabled(MainActivity.this);
                    }
                } catch (Exception error) {
                    callbackError("onPurchaseCapacity", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void getPurchaseCapacityStatus(String capacityCheckId) {
            new Thread(() -> {
                try {
                    callback("onPurchaseCapacity", new ApiClient(MainActivity.this)
                            .purchaseCapacityStatus(capacityCheckId));
                } catch (Exception error) {
                    callbackError("onPurchaseCapacity", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void loadDashboard() {
            if (!beginViewRead("dashboard", 3000L)) return;
            final String requestedProfile = AppConfig.profileId(MainActivity.this);
            new Thread(() -> {
                try {
                    if (!AppConfig.isRobotMode(MainActivity.this)) {
                        RobotService.startEnabled(MainActivity.this);
                        JSONObject cached = RobotService.cachedRemoteDashboard(MainActivity.this,
                                AppConfig.profileId(MainActivity.this), 6_000L);
                        if (cached != null) {
                            cached.put("_bir_remote_cache", true);
                            rememberOfficialIdentity(cached);
                            callback("onDashboard", cached);
                            return;
                        }
                    }
                    JSONObject dashboard = ApiClient.forProfile(MainActivity.this, requestedProfile).dashboard();
                    if (!requestedProfile.equals(AppConfig.profileId(MainActivity.this))) return;
                    rememberOfficialIdentity(dashboard);
                    callback("onDashboard", dashboard);
                } catch (Exception error) {
                    callbackError("onDashboard", error);
                }
            }).start();
        }

        private final java.util.Map<String, Long> reads = new java.util.HashMap<>();
        private synchronized boolean beginViewRead(String action, long spacing) {
            String key = AppConfig.profileId(MainActivity.this) + "/" + action;
            long now = android.os.SystemClock.elapsedRealtime();
            Long last = reads.get(key);
            if (last != null && now - last < spacing) return false;
            reads.put(key, now);
            return true;
        }

        private void rememberOfficialIdentity(JSONObject dashboard) {
            if (dashboard == null) return;
            String internal = AppConfig.nodeCode(MainActivity.this);
            JSONArray nodes = dashboard.optJSONArray("nodes");
            if (nodes == null) return;
            for (int i = 0; i < nodes.length(); i++) {
                JSONObject row = nodes.optJSONObject(i);
                if (row == null || !internal.equalsIgnoreCase(row.optString("node_code", ""))) continue;
                AppConfig.updateOfficialIdentity(MainActivity.this, AppConfig.profileId(MainActivity.this),
                        row.optString("official_node_code", internal),
                        row.optString("official_parent_node_code", AppConfig.parentNode(MainActivity.this)));
                return;
            }
        }

        @JavascriptInterface
        public void refreshDashboardLive() {
            new Thread(() -> {
                try {
                    JSONObject audit = new ApiClient(MainActivity.this).networkBalanceAudit();
                    audit.put("_action", "network_balance_audit");
                    callback("onPlatformAction", audit);
                    JSONObject dashboard = new ApiClient(MainActivity.this).dashboard();
                    rememberOfficialIdentity(dashboard);
                    callback("onDashboard", dashboard);
                    if (AppConfig.anyRobotEnabled(MainActivity.this)) {
                        RobotService.startEnabled(MainActivity.this);
                    }
                } catch (Exception error) {
                    callbackError("onPlatformAction", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void getCommandStatus(String commandId) {
            new Thread(() -> {
                try {
                    callback("onCommandStatus", new ApiClient(MainActivity.this).commandStatus(commandId));
                } catch (Exception error) {
                    callbackError("onCommandStatus", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void cancelCommand(String commandId) {
            new Thread(() -> {
                try {
                    callback("onCommandCancelled", new ApiClient(MainActivity.this).cancelCommand(commandId));
                } catch (Exception error) {
                    callbackError("onCommandCancelled", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void startRobot() {
            runOnUiThread(() -> startRobotSafely());
        }

        @JavascriptInterface
        public void stopRobot() {
            runOnUiThread(() -> {
                RobotService.stop(MainActivity.this);
                refreshNativeStatus();
            });
        }

        @JavascriptInterface
        public void openManagement() {
            runOnUiThread(() -> setManagementOpen(true));
        }

        @JavascriptInterface
        public void openAccounts() {
            runOnUiThread(() -> showAccountManager());
        }

        @JavascriptInterface
        public String getUiLanguage() {
            return AppConfig.prefs(MainActivity.this).getString(UI_LANGUAGE_KEY, "fr");
        }

        @JavascriptInterface
        public void setUiLanguage(String value) {
            String language = "en".equalsIgnoreCase(value) ? "en" : "fr";
            AppConfig.prefs(MainActivity.this).edit().putString(UI_LANGUAGE_KEY, language).commit();
        }

        @JavascriptInterface
        public boolean isMockWorkspace() {
            return isMockWorkspaceActive();
        }

        @JavascriptInterface
        public boolean isOwnerAdminWorkspace() { return isOwnerAdminWorkspaceActive(); }

        @JavascriptInterface
        public boolean isSuperAdminWorkspace() { return isSuperAdminWorkspaceActive(); }

        @JavascriptInterface
        public void exitOwnerAdminWorkspace() {
            runOnUiThread(() -> {
                String returnProfile = AppConfig.prefs(MainActivity.this).getString(OWNER_ADMIN_RETURN_PROFILE_KEY, "");
                AppConfig.prefs(MainActivity.this).edit().putBoolean(OWNER_ADMIN_WORKSPACE_KEY, false)
                        .putBoolean(SUPER_ADMIN_WORKSPACE_KEY, false)
                        .remove(OWNER_ADMIN_RETURN_PROFILE_KEY).commit();
                touchOwnerSession();
                if (!returnProfile.isEmpty()) AppConfig.activateProfile(MainActivity.this, returnProfile);
                recreate();
            });
        }

        @JavascriptInterface
        public void exitMockWorkspace() {
            runOnUiThread(() -> {
                String returnProfile = AppConfig.prefs(MainActivity.this).getString(MOCK_RETURN_PROFILE_KEY, "");
                AppConfig.prefs(MainActivity.this).edit()
                        .putBoolean(MOCK_WORKSPACE_KEY, false)
                        .remove(MOCK_RETURN_PROFILE_KEY)
                        .commit();
                touchOwnerSession();
                if (!returnProfile.isEmpty()) AppConfig.activateProfile(MainActivity.this, returnProfile);
                recreate();
            });
        }

        @JavascriptInterface
        public void loadMockNationalSnapshot() {
            new Thread(() -> {
                try { callback("onMockNationalSnapshot", mockNationalSnapshot()); }
                catch (Exception error) { callbackError("onMockNationalSnapshot", error); }
            }).start();
        }

        @JavascriptInterface
        public void setMockRouteProfile(String profileId) {
            if (!isMockWorkspaceActive()) {
                callbackError("onMockRouteChanged", new SecurityException("Compte MOCK propriétaire requis."));
                return;
            }
            if (!isDaeProfile(profileId)) {
                callbackError("onMockRouteChanged", new SecurityException("La route MOCK doit être un DAE réel appairé sur ce téléphone."));
                return;
            }
            AppConfig.prefs(MainActivity.this).edit().putString(MOCK_ROUTE_PROFILE_KEY, profileId).commit();
            try {
                JSONObject data = new JSONObject();
                data.put("profile_id", profileId);
                data.put("node_code", AppConfig.nodeCode(MainActivity.this, profileId));
                callback("onMockRouteChanged", data);
            } catch (Exception error) { callbackError("onMockRouteChanged", error); }
        }

        @JavascriptInterface
        public void openPinSettings() {
            runOnUiThread(() -> showPinEditorDialog());
        }

        @JavascriptInterface
        public void changeOperatorPin() {
            runOnUiThread(() -> showOperatorPinChangeDialog());
        }

        @JavascriptInterface
        public void resetOperatorPin() {
            runOnUiThread(() -> confirmResetOperatorPin());
        }

        @JavascriptInterface
        public void openBatteryOptimizationSettings() {
            runOnUiThread(MainActivity.this::openBatterySettings);
        }

        @JavascriptInterface
        public void verifySim() {
            runOnUiThread(() -> confirmAndBindCurrentSim());
        }

        @JavascriptInterface
        public void prepareRobotPermissions() {
            runOnUiThread(() -> MainActivity.this.prepareRobotPermissions());
        }

        @JavascriptInterface
        public void platformAction(String action, String payloadJson) {
            final String sourceProfile = AppConfig.profileId(MainActivity.this);
            String normalizedAction = action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
            if (("platform_snapshot".equals(normalizedAction) || ("commission_policy".equals(normalizedAction) && (payloadJson == null || !payloadJson.contains("\"_counter\"")))
                    || "ops_cockpit".equals(normalizedAction)) && !beginViewRead(normalizedAction, 1500L)) return;
            if ((normalizedAction.startsWith("mercenary_") || normalizedAction.startsWith("monetization_"))
                    && !isMockWorkspaceActive()) {
                callbackError("onPlatformAction", new SecurityException(
                        "Cette rubrique est réservée au compte MOCK propriétaire."));
                return;
            }
            new Thread(() -> {
                String counter = "";
                try {
                    JSONObject payload = payloadJson == null || payloadJson.trim().isEmpty()
                            ? new JSONObject() : new JSONObject(payloadJson);
                    counter = payload.optString("_counter", "");
                    payload.remove("_counter");
                    ApiClient client = new ApiClient(MainActivity.this);
                    if (normalizedAction.startsWith("owner_")) {
                        boolean superAdmin = isSuperAdminWorkspaceActive();
                        if (!superAdmin && !isOwnerAdminWorkspaceActive()) throw new SecurityException("Compte ADMIN / SUPER-ADMIN requis.");
                        String ownerKind = superAdmin ? "SUPER_ADMIN" : "OWNER_ADMIN";
                        String ownerToken = SecureOwnerStore.token(MainActivity.this, ownerKind);
                        if (ownerToken.isEmpty()) throw new SecurityException("Entitlement propriétaire absent ou illisible.");
                        client.withOwnerToken(ownerToken);
                    }
                    if (isMockWorkspaceActive() && normalizedAction.startsWith("mercenary_")) {
                        String routeProfile = mockRouteProfile();
                        if (!isDaeProfile(routeProfile)) {
                            throw new SecurityException("Aucun DAE réel appairé n’est disponible comme route MOCK.");
                        }
                        client = ApiClient.forProfile(MainActivity.this, routeProfile);
                        String mockOwnerToken = SecureOwnerStore.token(MainActivity.this, "MOCK_OWNER");
                        if (!mockOwnerToken.isEmpty()) {
                            client.withOwnerToken(mockOwnerToken);
                            payload.put("mock_owner_entitled", true);
                        }
                    }
                    JSONObject data = client.platformAction(action, payload);
                    if (!sourceProfile.equals(AppConfig.profileId(MainActivity.this))) return;
                    data.put("_action", action == null ? "" : action);
                    if (isMockWorkspaceActive()) data.put("_mock_route_node_code",
                            AppConfig.nodeCode(MainActivity.this, mockRouteProfile()));
                    if (!counter.isEmpty()) data.put("_counter", counter);
                    callback(counter.isEmpty() ? "onPlatformAction" : "onCounterAction", data);
                } catch (Exception error) {
                    if (!sourceProfile.equals(AppConfig.profileId(MainActivity.this))) return;
                    if (!counter.isEmpty() || normalizedAction.startsWith("bir_")) {
                        try {
                            JSONObject problem = new JSONObject();
                            problem.put("_action", normalizedAction);
                            problem.put("error", true);
                            problem.put("message", readable(error));
                            problem.put("_counter", counter);
                            callback(counter.isEmpty() ? "onPlatformAction" : "onCounterAction", problem);
                        } catch (Exception ignored) {}
                    } else callbackError("onPlatformAction", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void executeRawUSSD(String raw) {
            if (mockDirectNetworkBlocked()) {
                runOnUiThread(() -> toast("Sandbox USSD refusée dans MOCK : choisissez un compte réseau réel."));
                return;
            }
            runOnUiThread(() -> {
                try {
                    if (!AppConfig.isRobotMode(MainActivity.this)) throw new IllegalStateException("Mode Robot requis.");
                    String ussd = raw == null ? "" : raw.trim();
                    if (!ussd.matches("\\*[0-9*]{1,80}#")) throw new IllegalArgumentException("Code USSD brut invalide.");
                    String pin = SecurePinStore.read(MainActivity.this, AppConfig.profileId(MainActivity.this));
                    if (!pin.isEmpty() && ussd.contains(pin)) throw new SecurityException("Le Sandbox refuse d’exposer le PIN enregistré au JavaScript.");
                    SimCallManager.placeUssdCall(MainActivity.this, ussd, AppConfig.profileId(MainActivity.this));
                    toast("Commande Sandbox lancée sur la SIM sélectionnée. Lisez le retour Blue dans la fenêtre Téléphone.");
                } catch (Exception error) { toast("Sandbox refusée : " + readable(error)); }
            });
        }

        @JavascriptInterface
        public String getOfflineStatus() {
            try {
                JSONObject data = new JSONObject();
                data.put("pending_events", LocalEventStore.pendingCount(MainActivity.this));
                data.put("relay_permissions", BirRelayManager.permissionsReady(MainActivity.this));
                data.put("mode", AppConfig.displayMode(AppConfig.mode(MainActivity.this)));
                return data.toString();
            } catch (Exception ignored) { return "{}"; }
        }

        @JavascriptInterface
        public void startBirRelay() {
            runOnUiThread(() -> {
                if (!BirRelayManager.permissionsReady(MainActivity.this)) {
                    requestPermissions(BirRelayManager.permissions(), 559);
                    toast(ui("Accordez l’autorisation Appareils à proximité puis touchez de nouveau B.I.R. Relay.",
                            "Grant Nearby devices permission, then tap B.I.R. Relay again."));
                    return;
                }
                toast(BirRelayManager.start(MainActivity.this));
            });
        }

        @JavascriptInterface
        public void syncOfflineNow() {
            new Thread(() -> { OfflineSyncManager.syncSome(MainActivity.this, 25);
                runOnUiThread(() -> toast(ui("Synchronisation locale relancée.", "Local synchronization restarted.")));
            }, "BIR-OfflineSync-v290").start();
        }

        @JavascriptInterface
        public void checkServerHealth() {
            new Thread(() -> {
                try {
                    callback("onServerHealth", new ApiClient(MainActivity.this).health());
                } catch (Exception error) {
                    callbackError("onServerHealth", error);
                }
            }).start();
        }

        @JavascriptInterface
        public void setFormEditing(boolean editing) {
            runOnUiThread(() -> {
                setManagementOpen(false);
                if (nativeStatus != null) nativeStatus.setVisibility(editing ? View.GONE : View.VISIBLE);
            });
        }
    }

    private void callback(String method, JSONObject data) {
        runOnUiThread(() -> {
            if (webView == null) return;
            String json = JSONObject.quote(data.toString());
            webView.evaluateJavascript("window.BlueMagicNative&&window.BlueMagicNative."
                    + method + "(JSON.parse(" + json + "));", null);
        });
    }

    private void callbackError(String method, Exception error) {
        try {
            JSONObject data = new JSONObject();
            data.put("error", true);
            data.put("message", readable(error));
            if (error instanceof ApiClient.ApiException) {
                data.put("code", ((ApiClient.ApiException) error).code);
            } else {
                data.put("code", error.getClass().getSimpleName());
            }
            callback(method, data);
        } catch (Exception ignored) {
        }
    }

    private static String validRequestId(String value) {
        if (value != null && value.matches("[A-Za-z0-9_-]{16,80}")) return value;
        return UUID.randomUUID().toString();
    }

    private LinearLayout verticalContainer() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        applyMagicBackground(layout);
        layout.setPadding(dp(18), dp(24), dp(18), dp(24));
        return layout;
    }

    private void applyMagicBackground(View view) {
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(74, 51, 10), Color.rgb(12, 48, 96), BACKGROUND});
        background.setGradientType(GradientDrawable.LINEAR_GRADIENT);
        view.setBackground(background);
    }

    private TextView title(String text) {
        TextView view = label(text);
        view.setTextSize(20);
        view.setTextColor(GOLD);
        view.setPadding(0, 0, 0, dp(16));
        return view;
    }

    private TextView help(String text) {
        TextView view = label(text);
        view.setTextColor(Color.LTGRAY);
        view.setTextSize(14);
        view.setPadding(0, dp(6), 0, dp(12));
        return view;
    }

    private TextView label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(Color.WHITE);
        return view;
    }

    private EditText field(String hint, String value, boolean secret) {
        EditText view = new EditText(this);
        view.setHint(hint);
        view.setText(value);
        view.setTextColor(Color.WHITE);
        view.setHintTextColor(Color.GRAY);
        view.setSingleLine(true);
        view.setBackgroundColor(SURFACE);
        view.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (secret) view.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(5), 0, dp(7));
        view.setLayoutParams(params);
        return view;
    }

    private Spinner spinner(String[] values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, values) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                styleSpinnerText(view);
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                TextView view = (TextView) super.getDropDownView(position, convertView, parent);
                styleSpinnerText(view);
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackgroundColor(Color.WHITE);
        return spinner;
    }

    private void styleSpinnerText(TextView view) {
        view.setTextColor(Color.BLACK);
        view.setBackgroundColor(Color.WHITE);
        view.setTextSize(16);
        view.setPadding(dp(12), dp(10), dp(12), dp(10));
    }

    private Button actionButton(String text, int color) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(color == CYAN || color == GOLD ? BACKGROUND : Color.WHITE);
        button.setBackgroundColor(color);
        button.setAllCaps(false);
        button.setTextSize(11);
        button.setPadding(dp(6), dp(3), dp(6), dp(3));
        button.setMinHeight(dp(42));
        return button;
    }

    private LinearLayout.LayoutParams weighted() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        params.setMargins(dp(2), dp(3), dp(2), dp(3));
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String value) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show();
    }

    private static String readable(Exception error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
