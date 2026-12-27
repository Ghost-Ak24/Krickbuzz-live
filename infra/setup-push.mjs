// Run from the repository root. Never print or rotate an existing key.
import { readFileSync, writeFileSync } from 'node:fs';
import { createECDH, randomBytes } from 'node:crypto';
import { execFileSync } from 'node:child_process';

const subject = process.argv[2];
if (!/^(https:\/\/\S+|mailto:[^\s@]+@\S+)$/.test(subject ?? '')) {
  throw Error('Supply an HTTPS project contact URL or mailto address.');
}
execFileSync('git', ['check-ignore', '--quiet', '.env']);
let file = readFileSync('.env', 'utf8');
const newline = file.includes('\r\n') ? '\r\n' : '\n';
const pair = createECDH('prime256v1');
const values = {
  VAPID_PUBLIC_KEY: pair.generateKeys().toString('base64url'),
  VAPID_PRIVATE_KEY: Buffer.from(pair.getPrivateKey('hex').padStart(64, '0'), 'hex').toString('base64url'),
  VAPID_SUBJECT: subject,
  PUSH_STORAGE_KEY: randomBytes(32).toString('base64'),
};
for (const [key, value] of Object.entries(values)) {
  const pattern = new RegExp('^[ \\t]*(?:export[ \\t]+)?' + key + '[ \\t]*=[^\\r\\n]*', 'gm');
  const rows = file.match(pattern) ?? [];
  if (rows.length > 1 || (rows.length && rows[0].split('=').slice(1).join('=').trim())) {
    throw Error('Push configuration already present or duplicated. No changes written.');
  }
  const line = key + '=' + value;
  if (rows.length) file = file.replace(pattern, () => line);
  else file += (file.endsWith('\n') ? '' : newline) + line + newline;
}
writeFileSync('.env', file);
console.log('Configured local wicket push. Restart the local backend to apply.');
