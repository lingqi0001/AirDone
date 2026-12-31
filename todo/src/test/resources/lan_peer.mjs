// Independent "chrono-lan" v1 peer for LanProtocolTest. It follows the iOS implementation
// (ITD/TodoReminders/Features/Data/LanSyncService.swift) step by step, but on Node's OpenSSL
// crypto instead of the JVM's, so the Kotlin side is checked against a second implementation of
// P-256 SPKI/ECDH, RFC 5869 HKDF and AES-256-GCM (the same primitives CryptoKit provides).
//
// Usage: node lan_peer.mjs <client|server> <port|0> <deviceId> <pairKeyBase64|-> <accept:true|false>
// Prints one JSON object per line: listening, code, pairKey, received, done, error.
import net from 'node:net';
import crypto from 'node:crypto';

const [mode, portArg, myId, storedArg, acceptArg] = process.argv.slice(2);
const storedKey = storedArg === '-' ? null : Buffer.from(storedArg, 'base64');
const out = (o) => process.stdout.write(JSON.stringify(o) + '\n');

class Framed {
  constructor(sock) {
    this.sock = sock;
    this.buf = Buffer.alloc(0);
    this.waiters = [];
    this.sendCounter = 0n;
    this.recvCounter = 0n;
    sock.on('data', (d) => { this.buf = Buffer.concat([this.buf, d]); this.pump(); });
    sock.on('end', () => { this.ended = true; this.pump(); });
    sock.on('error', (e) => { this.err = e; this.pump(); });
  }
  pump() {
    while (this.waiters.length) {
      if (this.buf.length >= 4) {
        const len = this.buf.readUInt32BE(0);
        if (this.buf.length >= 4 + len) {
          const frame = Buffer.from(this.buf.subarray(4, 4 + len));
          this.buf = this.buf.subarray(4 + len);
          this.waiters.shift().resolve(frame);
          continue;
        }
      }
      if (this.ended || this.err) { this.waiters.shift().reject(this.err || new Error('closed')); continue; }
      break;
    }
  }
  readFrame() { return new Promise((resolve, reject) => { this.waiters.push({ resolve, reject }); this.pump(); }); }
  writeFrame(payload) {
    const header = Buffer.alloc(4);
    header.writeUInt32BE(payload.length);
    this.sock.write(Buffer.concat([header, payload]));
  }
  nonce(counter) { const n = Buffer.alloc(12); n.writeBigUInt64BE(counter, 4); return n; }
  send(obj) {
    const cipher = crypto.createCipheriv('aes-256-gcm', this.sendKey, this.nonce(this.sendCounter++));
    const ct = Buffer.concat([cipher.update(Buffer.from(JSON.stringify(obj), 'utf8')), cipher.final()]);
    this.writeFrame(Buffer.concat([ct, cipher.getAuthTag()]));
  }
  async receive(type) {
    const raw = await this.readFrame();
    const decipher = crypto.createDecipheriv('aes-256-gcm', this.recvKey, this.nonce(this.recvCounter++));
    decipher.setAuthTag(raw.subarray(raw.length - 16));
    const plain = Buffer.concat([decipher.update(raw.subarray(0, raw.length - 16)), decipher.final()]);
    const msg = JSON.parse(plain.toString('utf8'));
    if (msg.t === 'error') throw new Error('peer:' + msg.message);
    if (msg.t !== type) throw new Error('expected ' + type + ', got ' + msg.t);
    return msg;
  }
}

const hkdf = (ikm, salt, info, n) => Buffer.from(crypto.hkdfSync('sha256', ikm, salt, Buffer.from(info, 'utf8'), n));
const hmac = (key, data) => crypto.createHmac('sha256', key).update(data).digest();

async function session(sock, isClient) {
  const f = new Framed(sock);
  const { publicKey, privateKey } = crypto.generateKeyPairSync('ec', { namedCurve: 'P-256' });
  const mine = Buffer.from(JSON.stringify({
    t: 'hello', v: 1, id: myId, name: 'node-peer',
    pk: publicKey.export({ type: 'spki', format: 'der' }).toString('base64'),
    nonce: crypto.randomBytes(16).toString('base64'),
  }), 'utf8');
  let theirs;
  if (isClient) { f.writeFrame(mine); theirs = await f.readFrame(); } else { theirs = await f.readFrame(); f.writeFrame(mine); }
  const hello = JSON.parse(theirs.toString('utf8'));
  if (hello.t === 'error') throw new Error('peer:' + hello.message);
  if (hello.t !== 'hello' || hello.v !== 1) throw new Error('bad hello');

  const peerKey = crypto.createPublicKey({ key: Buffer.from(hello.pk, 'base64'), format: 'der', type: 'spki' });
  const shared = crypto.diffieHellman({ privateKey, publicKey: peerKey });
  const transcript = crypto.createHash('sha256').update(isClient ? Buffer.concat([mine, theirs]) : Buffer.concat([theirs, mine])).digest();
  const c2s = hkdf(shared, transcript, 'chrono-lan/c2s', 32);
  const s2c = hkdf(shared, transcript, 'chrono-lan/s2c', 32);
  const sas = hkdf(shared, transcript, 'chrono-lan/sas', 4).readUInt32BE(0) % 1000000;
  const code = String(Math.floor(sas / 1000)).padStart(3, '0') + ' ' + String(sas % 1000).padStart(3, '0');
  const pairKey = hkdf(shared, transcript, 'chrono-lan/pair', 32);
  f.sendKey = isClient ? c2s : s2c;
  f.recvKey = isClient ? s2c : c2s;

  const myRole = isClient ? 'client' : 'server';
  const peerRole = isClient ? 'server' : 'client';
  const auth = { t: 'auth' };
  if (storedKey) auth.mac = hmac(storedKey, Buffer.concat([transcript, Buffer.from(myRole)])).toString('base64');
  let peerAuth;
  if (isClient) { f.send(auth); peerAuth = await f.receive('auth'); } else { peerAuth = await f.receive('auth'); f.send(auth); }
  const trusted = !!(storedKey && peerAuth.mac &&
    Buffer.from(peerAuth.mac, 'base64').equals(hmac(storedKey, Buffer.concat([transcript, Buffer.from(peerRole)]))));
  out({ event: 'code', code, trusted, peerId: hello.id, peerName: hello.name });

  const accepted = trusted || acceptArg === 'true';
  f.send({ t: 'confirm', ok: accepted });
  if (!accepted) throw new Error('cancelled');
  const peerConfirm = await f.receive('confirm');
  if (peerConfirm.ok !== true) throw new Error('declined');
  if (!trusted) out({ event: 'pairKey', key: pairKey.toString('base64') });

  if (isClient) {
    f.send({ t: 'snapshot', data: 'node-local' });
    out({ event: 'received', data: (await f.receive('snapshot')).data });
    f.send({ t: 'merged', data: 'node-merged' });
    await f.receive('done');
  } else {
    out({ event: 'received', data: (await f.receive('snapshot')).data });
    f.send({ t: 'snapshot', data: 'node-local' });
    out({ event: 'received', data: (await f.receive('merged')).data });
    f.send({ t: 'done' });
  }
  out({ event: 'done' });
  sock.end();
}

const fail = (sock) => (e) => { out({ event: 'error', message: e.message }); sock.destroy(); };
if (mode === 'client') {
  const sock = net.connect(Number(portArg), '127.0.0.1', () => session(sock, true).catch(fail(sock)));
  sock.on('error', fail(sock));
} else {
  const server = net.createServer((sock) => {
    session(sock, false).catch(fail(sock)).finally(() => server.close());
  });
  server.listen(0, '127.0.0.1', () => out({ event: 'listening', port: server.address().port }));
}
