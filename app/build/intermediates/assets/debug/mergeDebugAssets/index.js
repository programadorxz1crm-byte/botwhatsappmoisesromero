
const { default: makeWASocket, useMultiFileAuthState, DisconnectReason } = require('@whiskeysockets/baileys');
const pino = require('pino');
const http = require('http');
const fs = require('fs');

let sock;

async function connectToWhatsApp() {
    const { state, saveCreds } = await useMultiFileAuthState('auth_info_baileys');

    sock = makeWASocket({
        logger: pino({ level: 'silent' }),
        printQRInTerminal: false, // Lo manejaremos nosotros
        auth: state,
    });

    sock.ev.on('connection.update', (update) => {
        const { connection, lastDisconnect, qr } = update;

        if(qr) {
            console.log('Nuevo QR, guárdalo en qr.txt');
            fs.writeFileSync('./qr.txt', qr);
        }

        if (connection === 'close') {
            const shouldReconnect = (lastDisconnect.error)?.output?.statusCode !== DisconnectReason.loggedOut;
            console.log('Conexión cerrada debido a', lastDisconnect.error, ', reconectando...', shouldReconnect);
            if (shouldReconnect) {
                connectToWhatsApp();
            }
        } else if (connection === 'open') {
            console.log('Conexión abierta');
            // Borrar el archivo QR si existe, ya no es necesario
            if (fs.existsSync('./qr.txt')) {
                fs.unlinkSync('./qr.txt');
            }
        }
    });

    sock.ev.on('creds.update', saveCreds);
}

async function sendFile(number, filePath) {
    if (!sock) {
        console.log('Error: El socket de WhatsApp no está inicializado.');
        return;
    }

    const fileExtension = filePath.split('.').pop().toLowerCase();
    let messageType = {};

    if (['jpeg', 'jpg', 'png'].includes(fileExtension)) {
        messageType = { image: { url: filePath } };
    } else if (['mp4', 'mov'].includes(fileExtension)) {
        messageType = { video: { url: filePath } };
    } else if (['mp3', 'ogg', 'wav'].includes(fileExtension)) {
        messageType = { audio: { url: filePath }, mimetype: 'audio/mp4' };
    } else {
        // Para otros tipos de archivo, enviarlo como documento
        messageType = { document: { url: filePath }, fileName: filePath.split('/').pop() };
    }

    const jid = number + '@s.whatsapp.net';
    await sock.sendMessage(jid, messageType);
    console.log(`Archivo enviado a ${jid}`);
}

async function sendMessage(number, message) {
    if (!sock) {
        console.log('Error: El socket de WhatsApp no está inicializado.');
        return;
    }
    const jid = number + '@s.whatsapp.net';
    await sock.sendMessage(jid, { text: message });
    console.log(`Mensaje enviado a ${jid}`);
}

const server = http.createServer((req, res) => {
    if (req.url === '/send' && req.method === 'POST') {
        let body = '';
        req.on('data', chunk => {
            body += chunk.toString();
        });
        req.on('end', () => {
            try {
                const { phoneNumber, fileBase64, fileName } = JSON.parse(body);
                if (phoneNumber && fileBase64 && fileName) {
                    const tempPath = `./${fileName}`;
                    fs.writeFileSync(tempPath, Buffer.from(fileBase64, 'base64'));

                    sendFile(phoneNumber, tempPath).then(() => {
                        // Opcional: borrar el archivo después de enviarlo
                        if (fs.existsSync(tempPath)) {
                            fs.unlinkSync(tempPath);
                        }
                    });

                    res.writeHead(200, { 'Content-Type': 'application/json' });
                    res.end(JSON.stringify({ status: 'ok', message: 'Comando de envío recibido.' }));
                } else {
                    throw new Error('Faltan parámetros: se requiere phoneNumber, fileBase64 y fileName.');
                }
            } catch (e) {
                res.writeHead(400, { 'Content-Type': 'application/json' });
                res.end(JSON.stringify({ status: 'error', message: e.message }));
            }
        });
    } else if (req.url === '/send-message' && req.method === 'POST') {
        let body = '';
        req.on('data', chunk => {
            body += chunk.toString();
        });
        req.on('end', () => {
            try {
                const { phoneNumber, message } = JSON.parse(body);
                if (phoneNumber && message) {
                    sendMessage(phoneNumber, message);
                    res.writeHead(200, { 'Content-Type': 'application/json' });
                    res.end(JSON.stringify({ status: 'ok', message: 'Comando de mensaje de texto recibido.' }));
                } else {
                    throw new Error('Faltan parámetros: se requiere phoneNumber y message.');
                }
            } catch (e) {
                res.writeHead(400, { 'Content-Type': 'application/json' });
                res.end(JSON.stringify({ status: 'error', message: e.message }));
            }
        });
    } else if (req.url === '/') {
        res.writeHead(200, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ status: 'online' }));
    } else if (req.url === '/qr') {
        if (fs.existsSync('./qr.txt')) {
            const qr = fs.readFileSync('./qr.txt', 'utf-8');
            res.end(JSON.stringify({ qr: qr }));
        } else {
            res.end(JSON.stringify({ qr: null }));
        }
    } else {
        res.writeHead(404, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ status: 'error', message: 'Not Found' }));
    }
});

server.listen(8080, '127.0.0.1', () => {
    console.log('Servidor HTTP escuchando en el puerto 8080');
    connectToWhatsApp();
});
