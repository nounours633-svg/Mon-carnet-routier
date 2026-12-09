/* Sauvegarde en ligne Mon Carnet Routier — Supabase
   La clé publishable est destinée au navigateur. La sécurité des données repose sur RLS. */
(() => {
  'use strict';

  const SUPABASE_URL = 'https://rkvyykgnohsoqnurzkvn.supabase.co';
  const SUPABASE_PUBLISHABLE_KEY = 'sb_publishable_ITWXlEN1xzyzNyiuPnFbQw_4zcRlrE2';
  const DAYS_KEY = 'monCarnetRoutierV2';
  const MEAL_RATE_KEY = 'monCarnetRoutierMealRateV1';
  const NIGHT_RATE_KEY = 'monCarnetRoutierNightRateV1';
  const CLOUD_RECOVERY_KEY = 'monCarnetRoutierCloudRecoveryV1';
  const LOCAL_OWNER_KEY = 'monCarnetRoutierCloudOwnerV1';

  let client = null;
  let currentUser = null;
  let syncTimer = null;
  let busy = false;

  function localDays() {
    try {
      const value = JSON.parse(localStorage.getItem(DAYS_KEY) || '[]');
      return Array.isArray(value) ? value : [];
    } catch (_) {
      return [];
    }
  }

  function setStatus(message, kind) {
    const node = document.getElementById('cloudBackupStatus');
    if (!node) return;
    node.textContent = message;
    node.dataset.state = kind || 'info';
  }

  function updateAccount(session) {
    const account = document.getElementById('cloudBackupAccount');
    const login = document.getElementById('cloudLoginBtn');
    const logout = document.getElementById('cloudLogoutBtn');
    const sync = document.getElementById('cloudSyncBtn');
    if (session && session.user) {
      currentUser = session.user;
      if (account) account.textContent = 'Compte connecté : ' + (session.user.email || 'compte Google');
      if (login) login.hidden = true;
      if (logout) logout.hidden = false;
      if (sync) sync.hidden = false;
    } else {
      currentUser = null;
      if (account) account.textContent = 'Aucun compte connecté';
      if (login) login.hidden = false;
      if (logout) logout.hidden = true;
      if (sync) sync.hidden = true;
    }
  }

  function installPanel() {
    const backup = document.getElementById('backup');
    if (!backup || document.getElementById('cloudBackupPanel')) return;
    const panel = document.createElement('div');
    panel.className = 'panel';
    panel.id = 'cloudBackupPanel';
    panel.innerHTML = `
      <h2 class="formtitle">Sauvegarde en ligne</h2>
      <p class="note">Connecte ton compte Google pour conserver une copie privée de tes journées en ligne. Tes données restent aussi enregistrées sur ce téléphone.</p>
      <p id="cloudBackupAccount" class="note">Vérification de la connexion…</p>
      <p id="cloudBackupStatus" class="note" role="status" aria-live="polite">Préparation de la sauvegarde en ligne…</p>
      <div class="btnrow">
        <button type="button" class="btn full" id="cloudLoginBtn">Se connecter avec Google</button>
        <button type="button" class="btn secondary" id="cloudSyncBtn" hidden>Synchroniser maintenant</button>
        <button type="button" class="btn danger" id="cloudLogoutBtn" hidden>Déconnecter ce compte</button>
      </div>
      <p class="note">La première connexion enverra les journées de ce téléphone vers ton compte. Sur un nouveau téléphone, les journées déjà sauvegardées pourront être récupérées.</p>
    `;
    backup.insertBefore(panel, backup.firstChild);

    document.getElementById('cloudLoginBtn').addEventListener('click', async () => {
      setStatus('Ouverture de la connexion Google…');
      const { error } = await client.auth.signInWithOAuth({
        provider: 'google',
        options: { redirectTo: window.location.origin + window.location.pathname }
      });
      if (error) setStatus('Connexion impossible : ' + error.message, 'error');
    });

    document.getElementById('cloudSyncBtn').addEventListener('click', () => syncNow());
    document.getElementById('cloudLogoutBtn').addEventListener('click', async () => {
      const { error } = await client.auth.signOut();
      if (error) setStatus('Déconnexion impossible : ' + error.message, 'error');
      else setStatus('Compte déconnecté. Les données restent sur ce téléphone.');
    });
  }

  function mergeDays(local, remote) {
    const result = [];
    const positions = new Map();
    const keyOf = (day, index, prefix) => {
      if (day && day.id !== undefined && day.id !== null && String(day.id) !== '') return 'id:' + String(day.id);
      if (day && day.date) return 'date:' + String(day.date);
      return prefix + ':' + index;
    };
    remote.forEach((day, index) => {
      const key = keyOf(day, index, 'cloud');
      positions.set(key, result.length);
      result.push(day);
    });
    local.forEach((day, index) => {
      const key = keyOf(day, index, 'local');
      if (positions.has(key)) result[positions.get(key)] = day;
      else {
        positions.set(key, result.length);
        result.push(day);
      }
    });
    return result.sort((a, b) => String(a.date || '').localeCompare(String(b.date || '')));
  }

  async function syncNow() {
    if (!client || !currentUser || busy) return;
    busy = true;
    setStatus('Synchronisation en cours…');
    try {
      const localOwner = localStorage.getItem(LOCAL_OWNER_KEY);
      if (localOwner && localOwner !== currentUser.id) {
        setStatus('Ces données locales sont déjà associées à un autre compte. Aucune synchronisation n’a été effectuée pour protéger la confidentialité.', 'error');
        return;
      }
      const { data: remote, error: readError } = await client
        .from('carnet_utilisateur')
        .select('user_id, jours, tarif_repas, tarif_nuitee, updated_at')
        .eq('user_id', currentUser.id)
        .maybeSingle();
      if (readError) throw readError;

      const local = localDays();
      const cloudDays = remote && Array.isArray(remote.jours) ? remote.jours : [];
      let combined;

      if (!remote) {
        combined = local;
      } else if (local.length === 0 && cloudDays.length > 0) {
        combined = cloudDays;
      } else {
        if (cloudDays.length && local.length) {
          try {
            localStorage.setItem(CLOUD_RECOVERY_KEY, JSON.stringify({
              savedAt: new Date().toISOString(),
              cloudDays: cloudDays
            }));
          } catch (_) {}
        }
        combined = mergeDays(local, cloudDays);
      }

      if (remote && localStorage.getItem(MEAL_RATE_KEY) === null && remote.tarif_repas !== null) {
        localStorage.setItem(MEAL_RATE_KEY, String(remote.tarif_repas));
      }
      if (remote && localStorage.getItem(NIGHT_RATE_KEY) === null && remote.tarif_nuitee !== null) {
        localStorage.setItem(NIGHT_RATE_KEY, String(remote.tarif_nuitee));
      }

      localStorage.setItem(DAYS_KEY, JSON.stringify(combined));
      const payload = {
        user_id: currentUser.id,
        jours: combined,
        tarif_repas: localStorage.getItem(MEAL_RATE_KEY),
        tarif_nuitee: localStorage.getItem(NIGHT_RATE_KEY),
        updated_at: new Date().toISOString()
      };
      const { error: writeError } = await client.from('carnet_utilisateur').upsert(payload, { onConflict: 'user_id' });
      if (writeError) throw writeError;
      localStorage.setItem(LOCAL_OWNER_KEY, currentUser.id);

      window.dispatchEvent(new CustomEvent('carnet-cloud-restored'));
      const stamp = new Date().toLocaleString('fr-FR');
      setStatus('Sauvegarde en ligne à jour · ' + combined.length + ' journée(s) · ' + stamp, 'success');
    } catch (error) {
      setStatus('Erreur de sauvegarde : ' + (error.message || 'erreur inconnue'), 'error');
    } finally {
      busy = false;
    }
  }

  function scheduleSync() {
    if (!currentUser) return;
    clearTimeout(syncTimer);
    syncTimer = setTimeout(() => syncNow(), 1800);
  }

  async function start() {
    if (!window.supabase || typeof window.supabase.createClient !== 'function') {
      setStatus('Le service de sauvegarde ne peut pas être chargé. Vérifie ta connexion internet.');
      return;
    }
    client = window.supabase.createClient(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY);
    const { data, error } = await client.auth.getSession();
    if (error) setStatus('Impossible de vérifier la connexion : ' + error.message, 'error');
    updateAccount(data && data.session);
    if (data && data.session) await syncNow();
    else setStatus('En attente de la connexion à ton compte Google.');

    client.auth.onAuthStateChange((event, session) => {
      updateAccount(session);
      if (session && session.user) {
        setStatus('Compte connecté. Vérification des journées sauvegardées…');
        setTimeout(() => syncNow(), 0);
      } else if (event === 'SIGNED_OUT') {
        setStatus('Compte déconnecté. Les données restent sur ce téléphone.');
      }
    });
  }

  window.carnetCloud = { scheduleSync, syncNow };
  installPanel();
  start();
})();
