import { initializeApp } from 'firebase/app';
import { Capacitor } from '@capacitor/core';
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signInWithCredential,
  createUserWithEmailAndPassword,
  signInWithEmailAndPassword,
  sendPasswordResetEmail,
  sendEmailVerification,
  updateProfile,
  signOut,
  onAuthStateChanged,
  type User,
  type UserCredential,
} from 'firebase/auth';
import {
  getFirestore,
  initializeFirestore,
  collection,
  doc,
  getDoc,
  getDocs,
  getDocsFromServer,
  getDocFromServer,
  setDoc,
  updateDoc,
  deleteDoc,
  query,
  where,
  limit,
  onSnapshot,
  writeBatch,
  serverTimestamp,
  type Unsubscribe,
} from 'firebase/firestore';
import firebaseConfig from '../firebase-applet-config.json';

const app = initializeApp(firebaseConfig);

function createFirestoreDb() {
  try {
    return initializeFirestore(
      app,
      {
        experimentalAutoDetectLongPolling: true,
        ignoreUndefinedProperties: true,
      },
      firebaseConfig.firestoreDatabaseId
    );
  } catch {
    return getFirestore(app, firebaseConfig.firestoreDatabaseId);
  }
}

export const db = createFirestoreDb();
export const auth = getAuth(app);

export const FIREBASE_PUBLIC_CONFIG = {
  apiKey: firebaseConfig.apiKey,
  authDomain: firebaseConfig.authDomain,
  projectId: firebaseConfig.projectId,
  appId: firebaseConfig.appId,
};

const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({
  prompt: 'select_account',
});

export enum OperationType {
  CREATE = 'create',
  UPDATE = 'update',
  DELETE = 'delete',
  LIST = 'list',
  GET = 'get',
  WRITE = 'write',
}

export interface FirestoreErrorInfo {
  error: string;
  operationType: OperationType;
  path: string | null;
  authInfo: {
    userId: string | undefined;
    email: string | null | undefined;
    emailVerified: boolean | undefined;
    isAnonymous: boolean | undefined;
    tenantId: string | null | undefined;
    providerInfo: {
      providerId: string;
      displayName: string | null;
      email: string | null;
      photoUrl: string | null;
    }[];
  };
}

export function handleFirestoreError(
  error: unknown,
  operationType: OperationType,
  path: string | null
): never {
  const errInfo: FirestoreErrorInfo = {
    error: error instanceof Error ? error.message : String(error),
    authInfo: {
      userId: auth.currentUser?.uid,
      email: auth.currentUser?.email,
      emailVerified: auth.currentUser?.emailVerified,
      isAnonymous: auth.currentUser?.isAnonymous,
      tenantId: auth.currentUser?.tenantId,
      providerInfo:
        auth.currentUser?.providerData.map((provider) => ({
          providerId: provider.providerId,
          displayName: provider.displayName,
          email: provider.email,
          photoUrl: provider.photoURL,
        })) || [],
    },
    operationType,
    path,
  };
  console.error('Firestore Error: ', JSON.stringify(errInfo));
  throw new Error(JSON.stringify(errInfo));
}

function isOfflineFirestoreError(error: unknown): boolean {
  if (!error) return false;
  const code = typeof (error as { code?: unknown }).code === 'string'
    ? (error as { code: string }).code.toLowerCase()
    : '';
  if (code === 'unavailable' || code === 'deadline-exceeded') return true;
  const msg = error instanceof Error ? error.message.toLowerCase() : String(error).toLowerCase();
  return (
    msg.includes('the client is offline') ||
    msg.includes('could not reach cloud firestore backend') ||
    msg.includes('network-request-failed') ||
    msg.includes('failed to get document because the client is offline')
  );
}

async function testConnection() {
  try {
    await getDocFromServer(doc(db, 'test', 'connection'));
  } catch (error) {
    if (error instanceof Error && error.message.includes('the client is offline')) {
      console.warn('Firestore backend unreachable right now; continuing in offline mode.');
    }
  }
}
void testConnection();

export interface CloudDownloadInput {
  id: string;
  name: string;
  enName?: string;
  isAudio: boolean;
  sourceUrl?: string;
  platform?: string;
  sizeText?: string;
  createdAtMs: number;
}

export interface CloudDownloadRecord extends CloudDownloadInput {
  uid: string;
}

export interface CloudPreferences {
  lang?: 'ar' | 'en';
  theme?: 'auto' | 'light' | 'dark';
  accKey?: 'green' | 'violet' | 'orange' | 'blue' | 'pink';
  dockPos?: 'bottom' | 'top';
  fontFamily?: string;
  fontSizeScale?: number;
}

export function sanitizeDownloadId(rawId: string): string {
  const cleaned = String(rawId || '')
    .replace(/[^a-zA-Z0-9_\-]/g, '_')
    .slice(0, 64);
  return cleaned || `${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
}

export type NativeGoogleSignInHandler = () => Promise<{ idToken?: string; accessToken?: string }>;

export async function signInWithGoogle(
  nativeGoogleSignIn?: NativeGoogleSignInHandler
): Promise<UserCredential | null> {
  if (Capacitor.isNativePlatform() && nativeGoogleSignIn) {
    const tokens = await nativeGoogleSignIn();
    const idToken = tokens?.idToken ? String(tokens.idToken) : undefined;
    const accessToken = tokens?.accessToken ? String(tokens.accessToken) : undefined;
    if (!idToken && !accessToken) {
      const err: any = new Error('NO_GOOGLE_CREDENTIAL');
      err.code = 'auth/cancelled-popup-request';
      throw err;
    }
    const cred = GoogleAuthProvider.credential(idToken || null, accessToken || null);
    return signInWithCredential(auth, cred);
  }

  try {
    return await signInWithPopup(auth, googleProvider);
  } catch (err: any) {
    const code = typeof err?.code === 'string' ? err.code : '';
    const isTopLevel = typeof window !== 'undefined' && window.self === window.top;
    if (
      isTopLevel &&
      (code === 'auth/popup-blocked' || code === 'auth/operation-not-supported-in-this-environment')
    ) {
      await signInWithRedirect(auth, googleProvider);
      return null;
    }
    throw err;
  }
}

export async function checkRedirectSignInResult(): Promise<UserCredential | null> {
  if (Capacitor.isNativePlatform()) return null;
  try {
    if (typeof window !== 'undefined' && window.self === window.top) {
      return await getRedirectResult(auth);
    }
  } catch (err) {
    throw err;
  }
  return null;
}

export async function signInWithEmail(email: string, password: string) {
  return signInWithEmailAndPassword(auth, email.trim(), password);
}

export async function signUpWithEmail(email: string, password: string, displayName?: string) {
  const cred = await createUserWithEmailAndPassword(auth, email.trim(), password);
  const cleanName = (displayName || '').trim().slice(0, 120);
  if (cleanName) {
    await updateProfile(cred.user, { displayName: cleanName }).catch(() => {});
  }
  await sendEmailVerification(cred.user).catch(() => {});
  return cred;
}

export async function resetPasswordWithEmail(email: string) {
  return sendPasswordResetEmail(auth, email.trim());
}

export async function resendVerificationEmail(user: User) {
  return sendEmailVerification(user);
}

export async function reloadAuthUser(): Promise<User | null> {
  if (!auth.currentUser) return null;
  await auth.currentUser.reload();
  await auth.currentUser.getIdToken(true);
  return auth.currentUser;
}

export async function signOutGoogle() {
  return signOut(auth);
}

export function subscribeAuthState(callback: (user: User | null) => void): Unsubscribe {
  return onAuthStateChanged(auth, callback);
}

export async function syncUserProfile(user: User): Promise<void> {
  if (!user?.uid) return;
  const path = `users/${user.uid}/private/info`;
  const profileRef = doc(db, 'users', user.uid, 'private', 'info');

  const payload: Record<string, unknown> = {
    uid: user.uid,
    updatedAt: serverTimestamp(),
  };
  if (user.displayName) payload.displayName = user.displayName.slice(0, 120);
  if (user.email) payload.email = user.email.slice(0, 254);
  if (user.photoURL) payload.photoURL = user.photoURL.slice(0, 500);

  let exists = false;
  try {
    const snap = await getDoc(profileRef);
    exists = snap.exists();
  } catch (err) {
    if (isOfflineFirestoreError(err)) return;
    handleFirestoreError(err, OperationType.GET, path);
  }

  if (exists) {
    const updatePayload: Record<string, unknown> = {
      updatedAt: serverTimestamp(),
    };
    if (user.displayName) updatePayload.displayName = user.displayName.slice(0, 120);
    if (user.email) updatePayload.email = user.email.slice(0, 254);
    if (user.photoURL) updatePayload.photoURL = user.photoURL.slice(0, 500);

    try {
      await updateDoc(profileRef, updatePayload);
    } catch (err) {
      if (isOfflineFirestoreError(err)) return;
      handleFirestoreError(err, OperationType.UPDATE, path);
    }
  } else {
    try {
      await setDoc(profileRef, payload);
    } catch (err) {
      if (isOfflineFirestoreError(err)) return;
      handleFirestoreError(err, OperationType.CREATE, path);
    }
  }
}

const VALID_ACC = new Set(['green', 'violet', 'orange', 'blue', 'pink']);

function sanitizePrefsPayload(uid: string, prefs: CloudPreferences, includeUid: boolean) {
  const payload: Record<string, unknown> = {
    updatedAt: serverTimestamp(),
  };
  if (includeUid) payload.uid = uid;
  if (prefs.lang === 'ar' || prefs.lang === 'en') payload.lang = prefs.lang;
  if (prefs.theme === 'auto' || prefs.theme === 'light' || prefs.theme === 'dark') {
    payload.theme = prefs.theme;
  }
  if (prefs.accKey && VALID_ACC.has(prefs.accKey)) payload.accKey = prefs.accKey;
  if (prefs.dockPos === 'bottom' || prefs.dockPos === 'top') payload.dockPos = prefs.dockPos;
  if (typeof prefs.fontFamily === 'string') {
    payload.fontFamily = prefs.fontFamily.slice(0, 60);
  }
  if (
    typeof prefs.fontSizeScale === 'number' &&
    Number.isFinite(prefs.fontSizeScale) &&
    prefs.fontSizeScale >= 0.7 &&
    prefs.fontSizeScale <= 2.0
  ) {
    payload.fontSizeScale = prefs.fontSizeScale;
  }
  return payload;
}

export async function saveUserPreferences(uid: string, prefs: CloudPreferences): Promise<void> {
  if (!uid) return;
  const path = `users/${uid}/preferences/app`;
  const prefRef = doc(db, 'users', uid, 'preferences', 'app');

  let exists = false;
  try {
    const snap = await getDoc(prefRef);
    exists = snap.exists();
  } catch (err) {
    if (isOfflineFirestoreError(err)) return;
    handleFirestoreError(err, OperationType.GET, path);
  }

  if (exists) {
    try {
      await updateDoc(prefRef, sanitizePrefsPayload(uid, prefs, false));
    } catch (err) {
      if (isOfflineFirestoreError(err)) return;
      handleFirestoreError(err, OperationType.UPDATE, path);
    }
  } else {
    try {
      await setDoc(prefRef, sanitizePrefsPayload(uid, prefs, true));
    } catch (err) {
      if (isOfflineFirestoreError(err)) return;
      handleFirestoreError(err, OperationType.CREATE, path);
    }
  }
}

export function subscribeUserPreferences(
  uid: string,
  onData: (prefs: CloudPreferences | null, meta: { fromCache: boolean }) => void,
  onError?: (err: unknown) => void
): Unsubscribe {
  const path = `users/${uid}/preferences/app`;
  const prefRef = doc(db, 'users', uid, 'preferences', 'app');
  return onSnapshot(
    prefRef,
    { includeMetadataChanges: true },
    (snap) => {
      if (!snap.exists()) {
        onData(null, { fromCache: snap.metadata.fromCache });
        return;
      }
      const d = snap.data();
      const prefs: CloudPreferences = {};
      if (d.lang === 'ar' || d.lang === 'en') prefs.lang = d.lang;
      if (d.theme === 'auto' || d.theme === 'light' || d.theme === 'dark') prefs.theme = d.theme;
      if (typeof d.accKey === 'string' && VALID_ACC.has(d.accKey)) {
        prefs.accKey = d.accKey as CloudPreferences['accKey'];
      }
      if (d.dockPos === 'bottom' || d.dockPos === 'top') prefs.dockPos = d.dockPos;
      if (typeof d.fontFamily === 'string') prefs.fontFamily = d.fontFamily.slice(0, 60);
      if (typeof d.fontSizeScale === 'number' && d.fontSizeScale >= 0.7 && d.fontSizeScale <= 2.0) {
        prefs.fontSizeScale = d.fontSizeScale;
      }
      onData(prefs, { fromCache: snap.metadata.fromCache });
    },
    (err) => {
      if (onError) onError(err);
      if (isOfflineFirestoreError(err)) return;
      handleFirestoreError(err, OperationType.GET, path);
    }
  );
}

function buildStrictDownloadDoc(uid: string, item: CloudDownloadInput) {
  const id = sanitizeDownloadId(item.id);
  const name = (item.name || (item.isAudio ? 'audio' : 'video')).trim().slice(0, 160) || 'download';
  const createdAtMs =
    typeof item.createdAtMs === 'number' && Number.isFinite(item.createdAtMs) && item.createdAtMs >= 0
      ? Math.floor(item.createdAtMs)
      : Date.now();

  const docData: Record<string, unknown> = {
    id,
    uid,
    name,
    isAudio: Boolean(item.isAudio),
    createdAtMs,
    createdAt: serverTimestamp(),
  };

  if (item.enName && item.enName.trim()) {
    docData.enName = item.enName.trim().slice(0, 160);
  }
  if (item.sourceUrl && item.sourceUrl.trim()) {
    docData.sourceUrl = item.sourceUrl.trim().slice(0, 1000);
  }
  if (item.platform && item.platform.trim()) {
    docData.platform = item.platform.trim().slice(0, 40);
  }
  if (item.sizeText && item.sizeText.trim() && item.sizeText.trim() !== '—') {
    docData.sizeText = item.sizeText.trim().slice(0, 32);
  }

  return { id, docData };
}

export async function uploadDownloadItems(
  uid: string,
  items: CloudDownloadInput[],
  knownCloudIds?: Set<string>
): Promise<number> {
  if (!uid || !items.length) return 0;
  const colPath = `users/${uid}/downloads`;
  const colRef = collection(db, 'users', uid, 'downloads');

  let existingIds = knownCloudIds;
  if (!existingIds) {
    try {
      const q = query(colRef, where('uid', '==', uid), limit(500));
      const snap = await getDocs(q);
      existingIds = new Set(snap.docs.map((d) => d.id));
    } catch (err) {
      if (isOfflineFirestoreError(err)) return 0;
      handleFirestoreError(err, OperationType.LIST, colPath);
    }
  }

  const deduped = new Map<string, { id: string; docData: Record<string, unknown> }>();
  for (const item of items) {
    const built = buildStrictDownloadDoc(uid, item);
    if (!existingIds!.has(built.id) && !deduped.has(built.id)) {
      deduped.set(built.id, built);
    }
  }

  const pending = Array.from(deduped.values());
  if (!pending.length) return 0;

  let uploaded = 0;
  for (let i = 0; i < pending.length; i += 400) {
    const chunk = pending.slice(i, i + 400);
    const batch = writeBatch(db);
    for (const { id, docData } of chunk) {
      batch.set(doc(db, 'users', uid, 'downloads', id), docData);
    }
    try {
      await batch.commit();
      for (const { id } of chunk) existingIds!.add(id);
      uploaded += chunk.length;
    } catch (batchErr) {
      if (isOfflineFirestoreError(batchErr)) return uploaded;
      // Recover per-item so an already-existing cloud doc (blocked by allow update: if false) doesn't block valid new records
      for (const { id, docData } of chunk) {
        const ref = doc(db, 'users', uid, 'downloads', id);
        try {
          const existingSnap = await getDocFromServer(ref);
          if (existingSnap.exists()) {
            existingIds!.add(id);
            continue;
          }
          await setDoc(ref, docData);
          existingIds!.add(id);
          uploaded += 1;
        } catch (itemErr) {
          if (isOfflineFirestoreError(itemErr)) return uploaded;
          handleFirestoreError(itemErr || batchErr, OperationType.WRITE, `${colPath}/${id}`);
        }
      }
    }
  }
  return uploaded;
}

export function subscribeUserDownloads(
  uid: string,
  onData: (records: CloudDownloadRecord[], meta: { fromCache: boolean }) => void,
  onError?: (err: unknown) => void
): Unsubscribe {
  const colPath = `users/${uid}/downloads`;
  const q = query(collection(db, 'users', uid, 'downloads'), where('uid', '==', uid), limit(500));

  return onSnapshot(
    q,
    { includeMetadataChanges: true },
    (snapshot) => {
      const records: CloudDownloadRecord[] = snapshot.docs.map((docSnap) => {
        const d = docSnap.data();
        return {
          id: typeof d.id === 'string' ? d.id : docSnap.id,
          uid: typeof d.uid === 'string' ? d.uid : uid,
          name: typeof d.name === 'string' ? d.name : 'download',
          enName: typeof d.enName === 'string' ? d.enName : undefined,
          isAudio: Boolean(d.isAudio),
          sourceUrl: typeof d.sourceUrl === 'string' ? d.sourceUrl : undefined,
          platform: typeof d.platform === 'string' ? d.platform : undefined,
          sizeText: typeof d.sizeText === 'string' ? d.sizeText : undefined,
          createdAtMs: typeof d.createdAtMs === 'number' ? d.createdAtMs : 0,
        };
      });
      records.sort((a, b) => b.createdAtMs - a.createdAtMs);
      onData(records, { fromCache: snapshot.metadata.fromCache });
    },
    (err) => {
      if (onError) onError(err);
      if (isOfflineFirestoreError(err)) return;
      handleFirestoreError(err, OperationType.LIST, colPath);
    }
  );
}

export async function deleteAllUserDownloads(uid: string): Promise<void> {
  if (!uid) return;
  const colPath = `users/${uid}/downloads`;
  const colRef = collection(db, 'users', uid, 'downloads');

  let docsToDelete;
  try {
    const snap = await getDocs(query(colRef, where('uid', '==', uid), limit(500)));
    docsToDelete = snap.docs;
  } catch (err) {
    handleFirestoreError(err, OperationType.LIST, colPath);
  }

  for (let i = 0; i < docsToDelete.length; i += 400) {
    const chunk = docsToDelete.slice(i, i + 400);
    const batch = writeBatch(db);
    for (const d of chunk) {
      batch.delete(d.ref);
    }
    try {
      await batch.commit();
    } catch (err) {
      handleFirestoreError(err, OperationType.DELETE, colPath);
    }
  }
}

export async function eraseAllCloudUserData(uid: string): Promise<void> {
  if (!uid) return;
  await deleteAllUserDownloads(uid);
  const infoPath = `users/${uid}/private/info`;
  try {
    const profileRef = doc(db, 'users', uid, 'private', 'info');
    const snap = await getDoc(profileRef);
    if (snap.exists()) {
      await deleteDoc(profileRef);
    }
  } catch (err) {
    handleFirestoreError(err, OperationType.DELETE, infoPath);
  }
  const prefsPath = `users/${uid}/preferences/app`;
  try {
    const prefRef = doc(db, 'users', uid, 'preferences', 'app');
    const snap = await getDoc(prefRef);
    if (snap.exists()) {
      await deleteDoc(prefRef);
    }
  } catch (err) {
    handleFirestoreError(err, OperationType.DELETE, prefsPath);
  }
}
