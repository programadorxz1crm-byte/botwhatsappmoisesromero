const { default: makeWASocket, useMultiFileAuthState, DisconnectReason } = require('@whiskeysockets/baileys');
const pino = require('pino');
const http = require('http');
const fs = require('fs');

let sock;
let pairingCode;

async function connectToWhatsApp() {
    const { state, saveCreds } = await useMultiFileAuthState('auth_info_baileys');

    sock = makeWASocket({
        logger: pino({ level: 'silent' }),
        printQRInTerminal: false,
        auth: state,
        browser: ['AutoSenderApp', 'Chrome', '1.0.0']
    });

    if (!sock.authState.creds.registered) {
        console.log('No estás registrado. Solicitando código de emparejamiento...');
        setTimeout(async () => {
            const code = await sock.requestPairingCode('584241278885'); // Reemplaza con un número de teléfono válido
            pairingCode = code;
            console.log('Tu código de emparejamiento es: ', code);
        }, 3000);
    }

    sock.ev.on('connection.update', (update) => {
        const { connection, lastDisconnect } = update;
        if (connection === 'close') {
            const shouldReconnect = (lastDisconnect.error)?.output?.statusCode !== DisconnectReason.loggedOut;
            console.log('Conexión cerrada, reconectando:', shouldReconnect);
            if (shouldReconnect) {
                connectToWhatsApp();
            }
        } else if (connection === 'open') {
            console.log('Conexión abierta');
            pairingCode = null; // Limpiar código después de conectar
        }
    });

    sock.ev.on('creds.update', saveCreds);

    // ... (El resto de las funciones sendFile y sendMessage se mantienen igual)
}

// ... (El servidor HTTP se mantiene igual, pero añadimos un endpoint para el código)

const server = http.createServer((req, res) => {
    res.setHeader('Content-Type', 'application/json');
    if (req.url === '/pairing-code') {
        res.writeHead(200);
        res.end(JSON.stringify({ code: pairingCode }));
    } else if (req.url === '/send' && req.method === 'POST') {
        // ... (lógica de /send)
    } else if (req.url === '/send-message' && req.method === 'POST') {
        // ... (lógica de /send-message)
    } else {
        res.writeHead(200);
        res.end(JSON.stringify({ status: 'online' }));
    }
});

server.listen(8080, '127.0.0.1', () => {
    console.log('Servidor HTTP escuchando en el puerto 8080');
    connectToWhatsApp();
});
