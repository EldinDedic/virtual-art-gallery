import {execFileSync} from 'node:child_process';
import {readFileSync} from 'node:fs';

// Nur Objektnummer und Pfad ausgeben, niemals den gefundenen Inhalt.
const git = (args, input) => execFileSync('git', args, {input, maxBuffer: 128 * 1024 * 1024});
const excluded = /(^|\/)(?:\.env(?!\.example$)(?:\..*)?|node_modules|\.angular|target|dist|\.idea|backups?|backend\/data|frontend\/public\/assets\/vag|backend\/src\/main\/resources\/static\/icons)(?:\/|$)|\.(?:zip|bundle|dump|backup|p12|pfx|jks|pem|key|pdf)$/i;
const markers = [
  /-----BEGIN (?:[A-Z]+ )?PRIVATE KEY-----/,
  /(?:gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{60,}|AKIA[A-Z0-9]{16})/,
  /(?:postgres(?:ql)?|https?):\/\/[^/\s:@]+:[^/\s@]+@/i,
  /^(?:DB_PASSWORD|ADMIN_PASSWORD|JWT_SECRET_BASE64|VAG_DEMO_\w+_PASSWORD)=[A-Za-z0-9+/=_!.-]{24,}$/m
];
const secrets = [];
for (const filename of process.argv.slice(2)) {
  for (const line of readFileSync(filename, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^[A-Z_0-9]*(?:PASSWORD|TOKEN|SECRET|KEY)[A-Z_0-9]*=(.+)$/);
    if (m && m[1].length >= 12) secrets.push(m[1]);
  }
}
const objects = new Map();
let failures = 0;
function add(id, name) {
  if (excluded.test(name)) {
    console.error('Unzulässiger Pfad', name);
    failures++;
  }
  objects.set(id, name);
}
for (const row of git(['rev-list','--objects','HEAD']).toString().trimEnd().split('\n')) {
  const [id, ...parts] = row.split(' ');
  add(id, parts.join(' '));
}
for (const row of git(['ls-files','--stage','-z']).toString().split('\0').filter(Boolean)) {
  const [meta, name] = row.split('\t');
  add(meta.split(' ')[1], name);
}
let scanned = 0;
const ids = [...objects.keys()];
for (let i=0; i<ids.length; i+=1024) {
  const chunk = ids.slice(i, i+1024);
  const bytes = git(['cat-file','--batch'],chunk.join('\n')+'\n');
  let pos = 0;
  for (const id of chunk) {
    const end = bytes.indexOf(10,pos);
    const [oid,type,size] = bytes.subarray(pos,end).toString().split(' ');
    if (oid !== id || !size) throw Error('Git-Objekt konnte nicht gelesen werden');
    pos = end+1+Number(size)+1;
    if (type !== 'blob' && type !== 'commit') continue;
    const value = bytes.subarray(end+1,pos-1).toString('utf8');
    scanned++;
    if (markers.some(pattern => pattern.test(value)) || secrets.some(s => value.includes(s))) {
      console.error('Prüfen',id.slice(0,10),objects.get(id));
      failures++;
    }
  }
}
console.log(scanned, 'Dateiversionen und Commits geprüft,', failures, 'Hinweise.');
if (failures) process.exitCode = 1;
