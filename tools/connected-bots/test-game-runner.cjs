const { VERSION, minecraft, MinecraftClient, plainText } = require('./protocol.cjs')

async function runScenario({ presetSlot, expectedPlayers, timeoutMs = 300000 }) {
  return new Promise((resolve, reject) => {
    console.log(`\n======================================================`)
    console.log(`LANCEMENT DU SCÉNARIO : slot ${presetSlot} (${expectedPlayers} joueurs)`)
    console.log(`======================================================`)

    const client = minecraft.createClient({
      version: VERSION,
      host: '127.0.0.1',
      port: 25576,
      username: 'Marcykyky',
      auth: 'offline',
      Client: MinecraftClient
    })

    let step = 'connecting'
    let currentWindow = null
    let matchStarted = false
    let matchEnded = false
    let winner = null
    const events = []
    const titles = []
    const wolfVotes = []
    const chatMessages = []

    const timer = setTimeout(() => {
      client.end()
      reject(new Error(`Timeout (${timeoutMs / 1000}s) atteint pour le scénario ${expectedPlayers} joueurs.`))
    }, timeoutMs)

    function finish(result) {
      clearTimeout(timer)
      setTimeout(() => {
        try { client.end() } catch {}
        resolve(result)
      }, 3000)
    }

    client.on('connect', () => {
      console.log(`[Admin] Connecté au serveur Paper. En attente de position...`)
    })

    client.on('position', () => {
      if (step === 'connecting') {
        step = 'opening_menu'
        console.log(`[Admin] Position reçue. Envoi de /nocturne test...`)
        client.write('chat_command', { command: 'nocturne test' })
      }
    })

    client.on('open_window', packet => {
      currentWindow = { id: packet.windowId, title: plainText(packet.windowTitle), stateId: 0 }
      console.log(`[Admin GUI] Menu ouvert: "${currentWindow.title}" (id=${packet.windowId})`)
    })

    client.on('window_items', packet => {
      if (!currentWindow || currentWindow.id !== packet.windowId) return
      currentWindow.stateId = packet.stateId

      if (step === 'opening_menu' && currentWindow.title === 'NOCTURNE | Parties avec bots') {
        step = 'opening_catalogue'
        console.log(`[Admin GUI] Clic sur Presets de partie (slot 12)...`)
        client.write('window_click', {
          windowId: packet.windowId,
          stateId: packet.stateId,
          slot: 12,
          mouseButton: 0,
          mode: 0,
          changedSlots: [],
          cursorItem: null
        })
      } else if (step === 'opening_catalogue' && currentWindow.title.includes('Presets de partie')) {
        step = 'selecting_preset'
        console.log(`[Admin GUI] Clic sur le preset cible (slot ${presetSlot})...`)
        client.write('window_click', {
          windowId: packet.windowId,
          stateId: packet.stateId,
          slot: presetSlot,
          mouseButton: 0,
          mode: 0,
          changedSlots: [],
          cursorItem: null
        })
      } else if (step === 'selecting_preset' && currentWindow.title.startsWith('Preset ·')) {
        step = 'confirming_launch'
        console.log(`[Admin GUI] Preset ouvert: "${currentWindow.title}". Clic sur Lancer (slot 51)...`)
        client.write('window_click', {
          windowId: packet.windowId,
          stateId: packet.stateId,
          slot: 51,
          mouseButton: 0,
          mode: 0,
          changedSlots: [],
          cursorItem: null
        })
      } else if (step === 'confirming_launch' && currentWindow.title.startsWith('Lancer ')) {
        step = 'match_launched'
        console.log(`[Admin GUI] Dialogue de confirmation: "${currentWindow.title}". Clic sur Confirmer (slot 20)...`)
        client.write('window_click', {
          windowId: packet.windowId,
          stateId: packet.stateId,
          slot: 20,
          mouseButton: 0,
          mode: 0,
          changedSlots: [],
          cursorItem: null
        })
      } else if (currentWindow.title.includes('Contrôle des bots') || currentWindow.title.includes('Supervision')) {
        if (!matchStarted) {
          matchStarted = true
          console.log(`[Admin GUI] Panneau de supervision actif: "${currentWindow.title}". La partie est lancée !`)
        }
      }
    })

    client.on('system_chat', packet => {
      const text = plainText(packet.content)
      if (text.trim()) {
        chatMessages.push(text)
        console.log(`[Chat] ${text}`)
        if (text.includes('Victoire') || text.includes('Chronique interrompue') || text.includes('Égalité')) {
          matchEnded = true
          winner = text
          console.log(`\n>>> FIN DE PARTIE DÉTECTÉE DANS LE CHAT : ${text} <<<\n`)
          finish({ success: true, winner, events, titles, wolfVotes, chatMessages })
        }
      }
    })

    client.on('player_chat', packet => {
      const text = plainText(packet.plainMessage ?? packet.unsignedChatContent ?? '')
      if (text.trim()) {
        chatMessages.push(text)
        console.log(`[PlayerChat] ${text}`)
      }
    })

    client.on('set_title_text', packet => {
      const text = plainText(packet.text)
      titles.push({ type: 'title', text, length: text.length })
      console.log(`[Title] ${text} (longueur: ${text.length})`)
      if (text.includes('Victoire') || text.includes('Égalité')) {
        matchEnded = true
        winner = text
        console.log(`\n>>> FIN DE PARTIE DÉTECTÉE DANS LE TITRE : ${text} <<<\n`)
        finish({ success: true, winner, events, titles, wolfVotes, chatMessages })
      }
    })

    client.on('set_subtitle_text', packet => {
      const text = plainText(packet.text)
      titles.push({ type: 'subtitle', text, length: text.length })
      console.log(`[Subtitle] ${text} (longueur: ${text.length})`)
    })

    client.on('set_action_bar_text', packet => {
      const text = plainText(packet.text)
      if (text.trim() && !text.includes('Journal')) {
        console.log(`[ActionBar] ${text}`)
      }
    })

    client.on('error', err => {
      console.error(`[Admin] Erreur client:`, err.message)
      clearTimeout(timer)
      reject(err)
    })

    client.on('end', reason => {
      console.log(`[Admin] Déconnecté (${reason}).`)
      if (!matchEnded) {
        clearTimeout(timer)
        reject(new Error(`Le client s'est déconnecté prématurément: ${reason}`))
      }
    })
  })
}

module.exports = { runScenario }
