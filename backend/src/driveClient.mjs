import { decryptSecret, encryptSecret, signPayload, verifySignedPayload } from './crypto.mjs';

const GOOGLE_AUTH_URL = 'https://accounts.google.com/o/oauth2/v2/auth';
const GOOGLE_TOKEN_URL = 'https://oauth2.googleapis.com/token';
const GOOGLE_USERINFO_URL = 'https://www.googleapis.com/oauth2/v2/userinfo';
const GOOGLE_REVOKE_URL = 'https://oauth2.googleapis.com/revoke';
const DRIVE_FILES_URL = 'https://www.googleapis.com/drive/v3/files';
const DRIVE_UPLOAD_URL = 'https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart';

// Narrowest practical permission supporting folder creation & daily register PDF uploads
export const GOOGLE_DRIVE_SCOPE = 'https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/userinfo.email';

export function isDriveOAuthConfigured(env) {
  return Boolean(
    env.GOOGLE_OAUTH_CLIENT_ID &&
    env.GOOGLE_OAUTH_CLIENT_SECRET &&
    env.GOOGLE_OAUTH_REDIRECT_URI
  );
}

export async function buildDriveConnectUrl(env, { hospitalId, staffUserId }) {
  if (!isDriveOAuthConfigured(env)) {
    return {
      configured: false,
      awaitingCredentials: [
        'GOOGLE_OAUTH_CLIENT_ID',
        'GOOGLE_OAUTH_CLIENT_SECRET',
        'GOOGLE_OAUTH_REDIRECT_URI'
      ],
      authUrl: null
    };
  }

  const state = await signPayload(
    {
      hospitalId,
      staffUserId,
      exp: Date.now() + 10 * 60 * 1000
    },
    env.SESSION_SIGNING_SECRET
  );

  const params = new URLSearchParams({
    client_id: env.GOOGLE_OAUTH_CLIENT_ID,
    redirect_uri: env.GOOGLE_OAUTH_REDIRECT_URI,
    response_type: 'code',
    scope: GOOGLE_DRIVE_SCOPE,
    access_type: 'offline',
    prompt: 'consent',
    include_granted_scopes: 'true',
    state
  });

  return {
    configured: true,
    awaitingCredentials: [],
    authUrl: `${GOOGLE_AUTH_URL}?${params.toString()}`
  };
}

export async function verifyDriveOAuthState(stateToken, env) {
  const payload = await verifySignedPayload(stateToken, env.SESSION_SIGNING_SECRET);
  if (!payload || !payload.hospitalId || !payload.exp || Date.now() > payload.exp) {
    return null;
  }
  return payload;
}

export async function exchangeCodeAndConnectDrive(
  env,
  { code, hospitalName },
  fetchImpl = fetch
) {
  const tokenRes = await fetchImpl(GOOGLE_TOKEN_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      code,
      client_id: env.GOOGLE_OAUTH_CLIENT_ID,
      client_secret: env.GOOGLE_OAUTH_CLIENT_SECRET,
      redirect_uri: env.GOOGLE_OAUTH_REDIRECT_URI,
      grant_type: 'authorization_code'
    })
  });
  if (!tokenRes.ok) {
    throw new Error(`Google OAuth token exchange failed (${tokenRes.status})`);
  }
  const tokenJson = await tokenRes.json();
  if (!tokenJson.access_token || !tokenJson.refresh_token) {
    throw new Error('Google OAuth did not return an offline refresh token');
  }

  const userRes = await fetchImpl(GOOGLE_USERINFO_URL, {
    headers: { Authorization: `Bearer ${tokenJson.access_token}` }
  });
  const userJson = userRes.ok ? await userRes.json() : {};
  const googleEmail = userJson.email || 'connected-hospital-drive@gmail.com';

  // Ensure root hospital folder exists: DOCTOR APPOINTMENTS / <Hospital Name>
  const rootAppFolderId = await findOrCreateFolder(
    tokenJson.access_token,
    'DOCTOR APPOINTMENTS',
    null,
    fetchImpl
  );
  const hospitalFolderId = await findOrCreateFolder(
    tokenJson.access_token,
    sanitizeFolderSegment(hospitalName),
    rootAppFolderId,
    fetchImpl
  );

  const encryptedRefreshToken = await encryptSecret(
    tokenJson.refresh_token,
    env.DRIVE_TOKEN_ENCRYPTION_KEY
  );

  return {
    googleEmail,
    encryptedRefreshToken,
    hospitalFolderId
  };
}

export async function uploadDailyRegisterPdfToHospitalDrive(
  env,
  {
    encryptedRefreshToken,
    hospitalFolderId,
    hospitalName,
    operatingDate,
    pdfBase64
  },
  fetchImpl = fetch
) {
  if (!isDriveOAuthConfigured(env)) {
    throw new Error('DRIVE_OAUTH_NOT_CONFIGURED');
  }

  const refreshToken = await decryptSecret(
    encryptedRefreshToken,
    env.DRIVE_TOKEN_ENCRYPTION_KEY
  );

  const accessRes = await fetchImpl(GOOGLE_TOKEN_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      client_id: env.GOOGLE_OAUTH_CLIENT_ID,
      client_secret: env.GOOGLE_OAUTH_CLIENT_SECRET,
      refresh_token: refreshToken,
      grant_type: 'refresh_token'
    })
  });
  if (!accessRes.ok) {
    throw new Error(`Drive token refresh failed (${accessRes.status})`);
  }
  const accessJson = await accessRes.json();
  const accessToken = accessJson.access_token;

  // Folder hierarchy: DOCTOR APPOINTMENTS / Hospital Name / Year / Month / Daily Register PDFs
  const [year, month] = operatingDate.split('-');
  const yearFolderId = await findOrCreateFolder(accessToken, year, hospitalFolderId, fetchImpl);
  const monthFolderId = await findOrCreateFolder(accessToken, month, yearFolderId, fetchImpl);
  const pdfsFolderId = await findOrCreateFolder(accessToken, 'Daily Register PDFs', monthFolderId, fetchImpl);

  const safeHospName = sanitizeFilenameSegment(hospitalName);
  const filename = `${operatingDate}_Daily_Register_${safeHospName}.pdf`;
  const folderPath = `DOCTOR APPOINTMENTS / ${sanitizeFolderSegment(hospitalName)} / ${year} / ${month} / Daily Register PDFs`;

  const boundary = `doctorappointments_${Date.now()}`;
  const metadataPart = JSON.stringify({
    name: filename,
    parents: [pdfsFolderId],
    mimeType: 'application/pdf'
  });
  const multipartBody = [
    `--${boundary}`,
    'Content-Type: application/json; charset=UTF-8',
    '',
    metadataPart,
    `--${boundary}`,
    'Content-Type: application/pdf',
    'Content-Transfer-Encoding: base64',
    '',
    pdfBase64,
    `--${boundary}--`
  ].join('\r\n');

  const uploadRes = await fetchImpl(DRIVE_UPLOAD_URL, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': `multipart/related; boundary=${boundary}`
    },
    body: multipartBody
  });
  if (!uploadRes.ok) {
    throw new Error(`Drive upload failed (${uploadRes.status})`);
  }
  const uploaded = await uploadRes.json();
  return {
    fileId: uploaded.id,
    filename,
    folderPath
  };
}

export async function revokeDriveConnection(env, encryptedRefreshToken, fetchImpl = fetch) {
  if (!encryptedRefreshToken) return;
  try {
    const refreshToken = await decryptSecret(encryptedRefreshToken, env.DRIVE_TOKEN_ENCRYPTION_KEY);
    await fetchImpl(`${GOOGLE_REVOKE_URL}?token=${encodeURIComponent(refreshToken)}`, {
      method: 'POST'
    });
  } catch {
    // Best-effort revocation; DB connection record is still disconnected
  }
}

async function findOrCreateFolder(accessToken, folderName, parentId, fetchImpl) {
  const escapedName = folderName.replace(/'/g, "\\'");
  const parentFilter = parentId ? ` and '${parentId}' in parents` : '';
  const query = `name = '${escapedName}' and mimeType = 'application/vnd.google-apps.folder' and trashed = false${parentFilter}`;
  const searchRes = await fetchImpl(
    `${DRIVE_FILES_URL}?q=${encodeURIComponent(query)}&fields=files(id,name)`,
    { headers: { Authorization: `Bearer ${accessToken}` } }
  );
  if (searchRes.ok) {
    const searchJson = await searchRes.json();
    if (Array.isArray(searchJson.files) && searchJson.files.length > 0) {
      return searchJson.files[0].id;
    }
  }
  const createRes = await fetchImpl(DRIVE_FILES_URL, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json'
    },
    body: JSON.stringify({
      name: folderName,
      mimeType: 'application/vnd.google-apps.folder',
      ...(parentId ? { parents: [parentId] } : {})
    })
  });
  if (!createRes.ok) {
    throw new Error(`Failed to create Drive folder ${folderName}`);
  }
  const created = await createRes.json();
  return created.id;
}

function sanitizeFolderSegment(name) {
  return String(name || 'Hospital').replace(/[\\/]/g, ' ').trim();
}

function sanitizeFilenameSegment(name) {
  return String(name || 'Hospital').replace(/[^a-zA-Z0-9_-]+/g, '_').replace(/^_+|_+$/g, '');
}
