const { readFile } = require('node:fs/promises')
const os = require('node:os')
const path = require('node:path')
const { setTimeout: sleep } = require('node:timers/promises')
const { BotClient, authorize } = require('./bot-client.cjs')

const PROFILE_NAME = /^[A-Za-z0-9_]{3,16}$/
const CONNECTED_TIMEOUT = 5000

function validPort (port) {
  return Number.isInteger(port) && port > 0 && port <= 65535
}

async function json (filename) {
  return JSON.parse((await readFile(filename, 'utf8')).replace(/^\uFEFF/, ''))
}

function parseArguments (args) {
  const modes = ['--local', '--offline', '--online', '--autoriser']
  const mode = modes.includes(args[0]) ? args.shift() : '--online'
  if (args.length > 1 || args[0]?.startsWith('-')) {
    throw new Error('Choisis un seul mode : --local, --offline, --online ou --autoriser.')
  }
  return { mode, file: path.resolve(args[0] ?? path.join(__dirname,
    mode === '--local' ? 'config.local.json' : mode === '--offline' ? 'config.vps.json' : 'config.json')) }
}

function validateMode (mode, manifest, minecraftPort) {
  if (manifest.minecraftPort !== undefined && manifest.minecraftPort !== minecraftPort) {
    throw new Error('Le port Minecraft ne correspond pas au serveur indiqué par le pont.')
  }
  if (mode === '--local' && (manifest.localOffline !== true || manifest.minecraftPort !== minecraftPort)
      || mode === '--offline' && (manifest.mainOffline !== true || manifest.localOffline === true || manifest.onlineMode !== false || minecraftPort !== 25565 || manifest.minecraftPort !== 25565)
      || mode === '--online' && (manifest.onlineMode === false || manifest.localOffline === true || manifest.mainOffline === true)) {
    throw new Error('Le mode choisi ne correspond pas à celui autorisé par le serveur Paper.')
  }
}

async function main () {
  const { mode, file } = parseArguments(process.argv.slice(2))
  const authorizing = mode === '--autoriser'
  const localOffline = mode === '--local' || mode === '--offline'
  const config = await json(file).catch(() => {
    throw new Error('Configuration illisible. Copie config.example.json vers config.json puis indique tes comptes.')
  })
  if (!validPort(config.minecraftPort) || typeof config.bridgeFile !== 'string' || !config.bridgeFile.trim()) {
    throw new Error('Vérifie minecraftPort et bridgeFile dans config.json.')
  }
  if (mode === '--offline' && config.minecraftPort !== 25565) throw new Error('Le mode VPS --offline exige minecraftPort: 25565.')
  if (!Array.isArray(config.accounts) || config.accounts.length < 1 || config.accounts.length > 24
      || config.accounts.some(name => typeof name !== 'string' || !PROFILE_NAME.test(name))
      || new Set(config.accounts.map(name => name.toLowerCase())).size !== config.accounts.length) {
    throw new Error('Indique 1 à 24 pseudonymes Java distincts dans accounts.')
  }
  const bridgePath = path.resolve(path.dirname(file), config.bridgeFile)
  const cache = path.join(process.env.LOCALAPPDATA ?? os.homedir(), 'Nocturne', 'bot-auth')
  if (authorizing) {
    for (const name of config.accounts) {
      console.log('Autorisation de ' + name + '…')
      await authorize(name, path.join(cache, name.toLowerCase()))
      console.log(name + ' est prêt à se connecter.')
    }
    return
  }
  const bots = new Map(config.accounts.map(name => [
    name.toLowerCase(), new BotClient(name, config.minecraftPort, path.join(cache, name.toLowerCase()), {
      acceptCodeOfConduct: config.acceptCodeOfConduct === true,
      localOffline
    })
  ]))
  const disconnectAll = () => bots.forEach(bot => bot.disconnect())
  let running = true
  const stop = () => {
    if (!running) return
    running = false
    disconnectAll()
    // A pending Microsoft device-code flow may retain timers. No sockets survive worker termination.
    setTimeout(() => process.exit(0), 1000).unref()
  }
  process.once('SIGINT', stop)
  process.once('SIGTERM', stop)

  console.log(localOffline
    ? 'Nocturne · ' + bots.size + ' bots locaux disponibles. Connexion à la demande de /nocturne test.'
    : 'Nocturne · ' + bots.size + ' profil(s) configuré(s). Les comptes se connectent lorsque le laboratoire les demande.')
  let endpoint = null
  let lastContact = 0
  let warningShown = false
  while (running) {
    try {
      const manifest = await json(bridgePath)
      if (!validPort(manifest.port) || typeof manifest.token !== 'string' || !/^[A-Za-z0-9_-]{32,256}$/.test(manifest.token)) {
        throw new Error('Manifest du pont invalide.')
      }
      validateMode(mode, manifest, config.minecraftPort)
      if (endpoint && (endpoint.token !== manifest.token || endpoint.port !== manifest.port)) {
        bots.forEach(bot => bot.bridgeRestarted())
      }
      endpoint = manifest
      const response = await fetch('http://127.0.0.1:' + endpoint.port + '/nocturne-bots/poll', {
        method: 'POST',
        redirect: 'error',
        headers: { authorization: 'Bearer ' + endpoint.token, 'content-type': 'application/json' },
        body: JSON.stringify({ bots: [...bots.values()].map(bot => bot.status()) }),
        signal: AbortSignal.timeout(1200)
      })
      if (!response.ok) throw new Error('Le pont a refusé la requête.')
      const { commands } = await response.json()
      if (!Array.isArray(commands)) throw new Error('Réponse du pont invalide.')
      if (!running) break
      if (warningShown) console.log('Pont Nocturne disponible.')
      warningShown = false
      lastContact = Date.now()
      for (const command of commands) {
        if (typeof command?.name === 'string') bots.get(command.name.toLowerCase())?.execute(command)
      }
      await sleep(250)
    } catch (error) {
      if (Date.now() - lastContact > CONNECTED_TIMEOUT) disconnectAll()
      if (!warningShown) console.log(error.code === 'ENOENT'
        ? 'En attente du pont Nocturne. Vérifie que Paper est démarré et que bridgeFile correspond au fichier du plugin.'
        : 'Pont Nocturne : ' + error.message)
      warningShown = true
      await sleep(500)
    }
  }
  disconnectAll()
}

module.exports = { parseArguments, validateMode }

if (require.main === module) {
  main().catch(error => {
    console.error(error.message)
    process.exitCode = 1
  })
}
