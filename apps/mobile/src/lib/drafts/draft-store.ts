import { Directory, Paths } from 'expo-file-system';
import { openDatabaseAsync, type SQLiteDatabase } from 'expo-sqlite';
import type { ListingDraft } from './draft';

/**
 * Brouillons et file d'envoi des annonces (ADR 0008), dans SQLite sur le téléphone. Chaque brouillon
 * appartient à un compte : un autre compte connecté sur le même téléphone ne le voit pas.
 */
let database: Promise<SQLiteDatabase> | null = null;

function db(): Promise<SQLiteDatabase> {
  database ??= openDatabaseAsync('agriconnect.db').then(async (opened) => {
    await opened.execAsync(`
      PRAGMA journal_mode = WAL;
      CREATE TABLE IF NOT EXISTS listing_drafts (
        id TEXT PRIMARY KEY NOT NULL,
        owner_id TEXT NOT NULL,
        status TEXT NOT NULL,
        data TEXT NOT NULL,
        updated_at TEXT NOT NULL
      );
      CREATE INDEX IF NOT EXISTS listing_drafts_owner ON listing_drafts (owner_id, updated_at);
    `);
    return opened;
  });
  return database;
}

export async function listDrafts(ownerId: string): Promise<ListingDraft[]> {
  const rows = await (
    await db()
  ).getAllAsync<{ data: string }>(
    'SELECT data FROM listing_drafts WHERE owner_id = ? ORDER BY updated_at DESC',
    ownerId,
  );
  return rows.map((row) => JSON.parse(row.data) as ListingDraft);
}

export async function getDraft(id: string, ownerId: string): Promise<ListingDraft | null> {
  const row = await (
    await db()
  ).getFirstAsync<{ data: string }>(
    'SELECT data FROM listing_drafts WHERE id = ? AND owner_id = ?',
    id,
    ownerId,
  );
  return row ? (JSON.parse(row.data) as ListingDraft) : null;
}

export async function saveDraft(draft: ListingDraft): Promise<ListingDraft> {
  const saved = { ...draft, updatedAt: new Date().toISOString() };
  await (
    await db()
  ).runAsync(
    `INSERT INTO listing_drafts (id, owner_id, status, data, updated_at) VALUES (?, ?, ?, ?, ?)
     ON CONFLICT (id) DO UPDATE SET status = excluded.status, data = excluded.data,
       updated_at = excluded.updated_at`,
    saved.id,
    saved.ownerId,
    saved.status,
    JSON.stringify(saved),
    saved.updatedAt,
  );
  return saved;
}

/** Supprime le brouillon et ses photos locales. */
export async function deleteDraft(id: string): Promise<void> {
  await (await db()).runAsync('DELETE FROM listing_drafts WHERE id = ?', id);
  draftPhotoDirectory(id, false)?.delete();
}

/** Dossier des photos d'un brouillon (`documents/drafts/<id>`), créé à la demande. */
export function draftPhotoDirectory(draftId: string, create = true): Directory | null {
  const directory = new Directory(Paths.document, 'drafts', draftId);
  if (directory.exists) return directory;
  if (!create) return null;
  directory.create({ intermediates: true });
  return directory;
}
