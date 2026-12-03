const net = require('node:net')
const { VERSION, minecraft, MinecraftClient, plainText } = require('./protocol.cjs')

function showDeviceCode (name, code, logger) {
  const uri = code.verification_uri ?? code.verificationUri
  const deviceCode = code.user_code ?? code.userCode
  logger.log('[' + name + '] Microsoft demande une autorisation. Ouvre ' + uri + ' et saisis ' + deviceCode + '.')
}

/** Cache the normal Microsoft profile and certificates without opening a Minecraft connection. */
function authorize (name, profilesFolder) {
  return new Promise((resolve, reject) => {
    const client = minecraft.createClient({
      version: VERSION,
      username: name,
      profilesFolder,
      auth: 'microsoft',
      onMsaCode: code => showDeviceCode(name, code, console),
      connect: authenticated => {
        if (authenticated.username?.toLowerCase() !== name.toLowerCase()) {
          reject(new Error('[' + name + '] Le profil Minecraft autorisé ne correspond pas au pseudo configuré.'))
        } else resolve()
      }
    })
    client.on('error', () => reject(new Error('[' + name + '] Authentification Microsoft en échec. Vérifie le compte et sa licence Java.')))
  })
}

class BotClient {
  constructor (name, port, profilesFolder, { acceptCodeOfConduct = false, localOffline = false, createClient = minecraft.createClient, logger = console } = {}) {
    this.name = name
    this.port = port
    this.profilesFolder = profilesFolder
    this.createClient = createClient
    this.logger = logger
    this.acceptCodeOfConduct = acceptCodeOfConduct
    this.localOffline = localOffline
    this.client = null
    this.wanted = false
    this.connected = false
    this.window = null
    this.loaded = false
    this.ack = null
    this.error = null
    this.seen = new Set()
    this.sequence = 0
    this.position = { x: 0, y: 0, z: 0, yaw: 0, pitch: 0 }
  }

  status () {
    const window = this.window?.ready ? this.window : null
    return {
      name: this.name,
      connected: this.connected,
      windowId: window?.id ?? null,
      title: window && window.title.length <= 140 ? window.title : null,
      ack: this.ack,
      error: this.error
    }
  }

  execute (command) {
    if (typeof command.id !== 'string' || this.seen.has(command.id)) return
    this.error = null
    try {
      switch (command.kind) {
        case 'connect':
          this.connect()
          break
        case 'disconnect':
          this.disconnect()
          break
        case 'open_journal':
          this.play('held_item_slot', { slotId: 0 })
          this.play('use_item', {
            hand: 'main_hand',
            sequence: ++this.sequence,
            rotation: { x: this.position.yaw, y: this.position.pitch }
          })
          break
        case 'click':
          this.click(command)
          break
        case 'close':
          if (this.window) {
            if (this.window.id !== command.windowId || (command.title != null && this.window.title !== command.title)) {
              throw new Error('Le menu a changé avant la fermeture.')
            }
            this.play('close_window', { windowId: this.window.id })
            this.window = null
          }
          break
        case 'player_vote':
          if (!Number.isSafeInteger(command.entityId) || command.entityId < 0) throw new Error('Entité de vote invalide.')
          this.play('attack', { entityId: command.entityId })
          break
        default:
          throw new Error('Commande du laboratoire inconnue.')
      }
    } catch (error) {
      this.error = error.message
    }
    this.ack = command.id
    this.seen.add(command.id)
    if (this.seen.size > 128) this.seen.delete(this.seen.values().next().value)
  }

  play (packet, fields) {
    if (!this.connected || this.client?.state !== 'play') throw new Error('Le client Minecraft n’est pas en jeu.')
    this.client.write(packet, fields)
  }

  click ({ windowId, title, slot, button = 0 }) {
    const window = this.window
    if (!window?.ready || window.id !== windowId || window.title !== title) {
      throw new Error('Le menu a changé avant le clic.')
    }
    if (!Number.isInteger(slot) || slot < 0 || !window.items[slot]?.itemCount || ![0, 1].includes(button)) {
      throw new Error('Le bouton demandé est absent du menu.')
    }
    this.play('window_click', {
      windowId: window.id, stateId: window.stateId, slot, mouseButton: button,
      mode: 0, changedSlots: [], cursorItem: null
    })
  }

  connect () {
    if (this.client) return
    this.wanted = true
    this.loaded = false
    this.sequence = 0
    this.position = { x: 0, y: 0, z: 0, yaw: 0, pitch: 0 }
    const connectSocket = authenticated => {
      if (authenticated !== this.client) return
      if (!this.wanted) {
        this.client = null
        return
      }
      if (authenticated.username?.toLowerCase() !== this.name.toLowerCase()) {
        this.client = null
        this.wanted = false
        this.error = 'Le profil Minecraft autorisé ne correspond pas au pseudo configuré.'
        this.logger.error('[' + this.name + '] ' + this.error)
        return
      }
      authenticated.setSocket(net.connect(this.port, '127.0.0.1'))
    }
    const client = this.createClient({
      version: VERSION,
      host: '127.0.0.1',
      port: this.port,
      username: this.name,
      profilesFolder: this.profilesFolder,
      auth: this.localOffline ? 'offline' : 'microsoft',
      Client: MinecraftClient,
      clientSettings: { locale: 'fr_fr', viewDistance: 2 },
      onMsaCode: code => {
        if (this.wanted) showDeviceCode(this.name, code, this.logger)
      },
      // Offline authentication calls the hook synchronously, before createClient returns.
      connect: this.localOffline ? authenticated => queueMicrotask(() => connectSocket(authenticated)) : connectSocket
    })
    this.client = client
    client.on('error', () => {
      if (client !== this.client) return
      // Authentication library errors can contain credentials or response payloads.
      this.error = client.socket
        ? 'Connexion ou protocole Minecraft en erreur. Consulte le journal du serveur.'
        : 'Authentification Microsoft en échec. Vérifie le compte et sa licence Java.'
      this.logger.error('[' + this.name + '] ' + this.error)
      if (client.socket) client.end('Erreur de connexion Nocturne')
      else {
        this.client = null
        this.wanted = false
      }
    })
    client.on('end', () => {
      if (client !== this.client) return
      if (this.wanted && !this.error) this.error = 'Le serveur Minecraft a fermé la connexion. Consulte son journal.'
      this.wanted = false
      this.client = null
      this.connected = false
      this.window = null
      this.logger.log('[' + this.name + '] Déconnecté.')
    })
    const rejected = packet => {
      if (client !== this.client) return
      let reason = packet.reason
      if (typeof reason === 'string') {
        try { reason = JSON.parse(reason) } catch { /* A literal text reason is also valid. */ }
      }
      const text = plainText(reason).replace(/[\x00-\x1F\x7F]/g, ' ').slice(0, 250)
      if (text && this.wanted) {
        this.error = text
        this.logger.error('[' + this.name + '] Minecraft : ' + text)
      }
    }
    client.on('disconnect', rejected)
    client.on('kick_disconnect', rejected)
    client.on('position', packet => {
      if (client !== this.client || !this.wanted) return
      const flags = packet.flags ?? {}
      for (const key of ['x', 'y', 'z', 'yaw', 'pitch']) {
        this.position[key] = packet[key] + (flags[key] ? this.position[key] : 0)
      }
      const { x, y, z, yaw, pitch } = this.position
      client.write('teleport_confirm', { teleportId: packet.teleportId, x, y, z, yRot: yaw, xRot: pitch })
      if (!this.loaded) {
        client.write('player_loaded', {})
        this.loaded = true
      }
      if (!this.connected) this.logger.log('[' + this.name + '] Connecté à Minecraft.')
      this.connected = true
    })
    client.on('respawn', () => {
      if (client !== this.client || !this.wanted) return
      this.loaded = false
    })
    client.on('open_window', packet => {
      if (client !== this.client || !this.wanted) return
      this.window = { id: packet.windowId, title: plainText(packet.windowTitle), ready: false, items: [], stateId: 0 }
    })
    client.on('window_items', packet => {
      if (client !== this.client || !this.wanted) return
      if (this.window?.id !== packet.windowId) return
      this.window.items = packet.items
      this.window.stateId = packet.stateId
      this.window.ready = true
    })
    client.on('set_slot', packet => {
      if (client !== this.client || !this.wanted) return
      if (this.window?.id !== packet.windowId) return
      this.window.items[packet.slot] = packet.item
      this.window.stateId = packet.stateId
    })
    client.on('close_window', packet => {
      if (client !== this.client) return
      if (this.window?.id === packet.windowId) this.window = null
    })
    client.on('add_resource_pack', packet => {
      if (client !== this.client || !this.wanted) return
      // This client has no renderer. Send the same response as a player's refusal.
      client.write('resource_pack_receive', { uuid: packet.uuid, result: 1 })
    })
    client.on('code_of_conduct', packet => {
      if (client !== this.client || !this.wanted) return
      if (this.acceptCodeOfConduct) {
        client.write('accept_code_of_conduct', {})
      } else {
        this.error = 'Le serveur demande d’accepter son règlement.'
        this.logger.error('[' + this.name + '] ' + this.error + '\n' + packet.contents)
        client.end('Règlement non accepté')
      }
    })
  }

  disconnect () {
    const current = this.client
    this.client = null
    this.wanted = false
    this.connected = false
    this.window = null
    this.loaded = false
    // If a device code is pending, connectSocket checks (authenticated !== this.client) and discards it.
    if (current?.socket) current.end('Fin de la partie de test Nocturne')
  }

  bridgeRestarted () {
    this.disconnect()
    this.ack = null
    this.error = null
    this.seen.clear()
  }
}

module.exports = { BotClient, authorize }
