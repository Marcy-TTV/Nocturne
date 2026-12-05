const assert = require('node:assert/strict')
const { spawn } = require('node:child_process')
const { EventEmitter, once } = require('node:events')
const { mkdtemp, writeFile, unlink, rmdir } = require('node:fs/promises')
const http = require('node:http')
const os = require('node:os')
const path = require('node:path')
const { test } = require('node:test')
const { BotClient } = require('./bot-client.cjs')
const { VERSION, minecraft } = require('./protocol.cjs')

function setup (options = {}) {
  const client = new EventEmitter()
  const packets = []
  let creation
  const serializer = minecraft.createSerializer({ state: 'play', isServer: false, version: VERSION })
  client.state = 'play'
  client.write = (name, params) => {
    const encoded = serializer.createPacketBuffer({ name, params })
    assert(encoded.length > 0)
    packets.push({ name, params })
  }
  client.end = reason => client.emit('end', reason)
  client.setSocket = () => assert.fail('Test de protocole sans connexion réseau.')
  const bot = new BotClient('ProfilBot', 25565, 'cache-inutilise', {
    ...options,
    logger: { log () {}, error () {} },
    createClient (configuration) {
      creation = configuration
      return client
    }
  })
  bot.execute({ id: 'connect', kind: 'connect' })
  assert.equal(creation.auth, 'microsoft')
  assert.equal(creation.disableChatSigning, undefined)
  assert.equal(creation.version, '26.3')
  return { bot, client, packets, creation }
}

test('a bot sends teleport acknowledgement, player loaded, and normal journal use', () => {
  const { bot, client, packets } = setup()
  assert.equal(bot.status().connected, false)
  client.emit('position', { teleportId: 1, x: 1, y: 70, z: 3, yaw: 10, pitch: 20 })
  assert.equal(bot.status().connected, true)
  bot.execute({ id: 'journal', kind: 'open_journal' })
  bot.execute({ id: 'journal', kind: 'open_journal' })
  assert.deepEqual(packets.map(packet => packet.name), ['teleport_confirm', 'player_loaded', 'held_item_slot', 'use_item'])
  assert.deepEqual(packets.at(-1).params.rotation, { x: 10, y: 20 })
  assert.equal(bot.status().ack, 'journal')
})

test('a bot waits for real window contents and sends a guarded click exactly once', () => {
  const { bot, client, packets } = setup()
  client.emit('position', { teleportId: 1, x: 0, y: 70, z: 0, yaw: 0, pitch: 0 })
  client.emit('open_window', { windowId: 5, windowTitle: { text: 'Journal de Nocturne' } })
  assert.equal(bot.status().windowId, null)
  client.emit('window_items', { windowId: 5, stateId: 7, items: [{ itemCount: 1 }] })
  assert.equal(bot.status().windowId, 5)

  bot.execute({ id: 'click', kind: 'click', windowId: 5, title: 'Journal de Nocturne', slot: 0 })
  bot.execute({ id: 'click', kind: 'click', windowId: 5, title: 'Journal de Nocturne', slot: 0 })
  bot.execute({ id: 'old', kind: 'click', windowId: 4, title: 'Journal de Nocturne', slot: 0 })
  assert.match(bot.status().error, /menu a changé/)
  assert.equal(packets.filter(packet => packet.name === 'window_click').length, 1)
  assert.deepEqual(packets.at(-1).params, {
    windowId: 5, stateId: 7, slot: 0, mouseButton: 0, mode: 0, changedSlots: [], cursorItem: null
  })
})

test('a bot decodes the wrapped text in a truncated inventory title before clicking', () => {
  const { bot, client, packets } = setup()
  client.emit('position', { teleportId: 1, x: 0, y: 70, z: 0, yaw: 0, pitch: 0 })
  const stem = 'Votre tour — Pouvoirs'
  client.emit('open_window', {
    windowId: 6,
    windowTitle: {
      type: 'compound',
      value: {
        text: { type: 'string', value: '' },
        extra: {
          type: 'list',
          value: {
            type: 'compound',
            value: [
              { text: { type: 'string', value: stem }, color: { type: 'string', value: 'dark_purple' } },
              { '': { type: 'string', value: '…' } }
            ]
          }
        }
      }
    }
  })
  client.emit('window_items', { windowId: 6, stateId: 7, items: [{ itemCount: 1 }] })

  const title = stem + '…'
  assert.equal(bot.status().title, title)
  bot.execute({ id: 'pack-vote', kind: 'click', windowId: 6, title, slot: 0 })
  assert.equal(packets.at(-1).name, 'window_click')
  assert.equal(bot.status().error, null)
})

test('the pinned Minecraft 26.3 protocol can serialize a player entity attack and refuse a pack', () => {
  const { bot, client, packets } = setup()
  client.emit('position', { teleportId: 1, x: 0, y: 70, z: 0, yaw: 0, pitch: 0 })
  bot.execute({ id: 'vote', kind: 'player_vote', entityId: 12 })
  client.emit('add_resource_pack', { uuid: '00000000-0000-0000-0000-000000000012' })
  assert.deepEqual(packets.slice(-2), [
    { name: 'attack', params: { entityId: 12 } },
    { name: 'resource_pack_receive', params: { uuid: '00000000-0000-0000-0000-000000000012', result: 1 } }
  ])
})

test('a delayed close command cannot close a newer menu', () => {
  const { bot, client, packets } = setup()
  client.emit('position', { teleportId: 1, x: 0, y: 70, z: 0, yaw: 0, pitch: 0 })
  client.emit('open_window', { windowId: 6, windowTitle: { text: 'Journal de Nocturne' } })
  client.emit('window_items', { windowId: 6, stateId: 7, items: [] })

  bot.execute({ id: 'old-close', kind: 'close', windowId: 5, title: 'Journal de Nocturne' })
  assert.match(bot.status().error, /menu a changé/)
  assert.equal(bot.status().windowId, 6)
  assert.equal(packets.filter(packet => packet.name === 'close_window').length, 0)

  bot.execute({ id: 'valid-close', kind: 'close', windowId: 6, title: 'Journal de Nocturne' })
  assert.equal(bot.status().error, null)
  assert.equal(bot.status().windowId, null)
  assert.deepEqual(packets.at(-1), { name: 'close_window', params: { windowId: 6 } })

  client.emit('open_window', { windowId: 7, windowTitle: { text: 'A'.repeat(141) } })
  client.emit('window_items', { windowId: 7, stateId: 8, items: [] })
  assert.equal(bot.status().title, null)
  bot.execute({ id: 'close-long-title', kind: 'close', windowId: 7, title: null })
  assert.equal(bot.status().windowId, null)
  assert.deepEqual(packets.at(-1), { name: 'close_window', params: { windowId: 7 } })
})

test('the Minecraft profile must match the configured name before opening a socket', () => {
  const { bot, client, creation } = setup()
  client.username = 'AutreProfil'
  creation.connect(client)
  assert.match(bot.status().error, /ne correspond pas/)
  assert.equal(bot.status().connected, false)
})

test('the worker reports configured names and acknowledges a local bridge command', { timeout: 10000 }, async () => {
  const folder = await mkdtemp(path.join(os.tmpdir(), 'nocturne-bridge-test-'))
  const token = 'x'.repeat(40)
  const configPath = path.join(folder, 'config.json')
  const bridgePath = path.join(folder, 'bridge.json')
  let verifyPoll
  let rejectPoll
  const observed = new Promise((resolve, reject) => { verifyPoll = resolve; rejectPoll = reject })
  const server = http.createServer(async (request, response) => {
    try {
      assert.equal(request.url, '/nocturne-bots/poll')
      assert.equal(request.method, 'POST')
      assert.equal(request.headers.authorization, 'Bearer ' + token)
      const chunks = []
      for await (const chunk of request) chunks.push(chunk)
      const { bots } = JSON.parse(Buffer.concat(chunks))
      assert.deepEqual(bots.map(bot => bot.name), ['ProfilBot'])
      assert.equal(bots[0].connected, false)
      response.setHeader('content-type', 'application/json')
      if (bots[0].ack === 'close-inactive') {
        assert.equal(bots[0].error, null)
        response.end('{"commands":[]}')
        verifyPoll()
      } else {
        response.end(JSON.stringify({ commands: [{ id: 'close-inactive', name: 'ProfilBot', kind: 'close' }] }))
      }
    } catch (error) {
      response.end()
      rejectPoll(error)
    }
  })
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  let worker
  let timeout
  try {
    await writeFile(configPath, JSON.stringify({ minecraftPort: 25565, bridgeFile: 'bridge.json', accounts: ['ProfilBot'] }))
    await writeFile(bridgePath, JSON.stringify({ port: server.address().port, token }))
    worker = spawn(process.execPath, [path.join(__dirname, 'nocturne-bots.cjs'), configPath], { windowsHide: true })
    const stopped = once(worker, 'exit').then(([code]) => { throw new Error('Worker exited before the bridge reply: ' + code) })
    const deadline = new Promise((resolve, reject) => {
      timeout = setTimeout(() => reject(new Error('No bridge poll within the deadline.')), 6000)
    })
    await Promise.race([observed, stopped, deadline])
  } finally {
    clearTimeout(timeout)
    if (worker && worker.exitCode == null) worker.kill()
    server.closeAllConnections()
    await new Promise(resolve => server.close(resolve))
    await unlink(configPath).catch(() => {})
    await unlink(bridgePath).catch(() => {})
    await rmdir(folder)
  }
})
const { parseArguments, validateMode } = require('./nocturne-bots.cjs')

test('offline VPS, local and Microsoft modes cannot select each other’s Paper instance', () => {
  const main = { mainOffline: true, onlineMode: false, minecraftPort: 25565 }
  const local = { localOffline: true, onlineMode: false, minecraftPort: 25576 }
  const online = { onlineMode: true, minecraftPort: 25565 }
  assert.equal(parseArguments(['--offline']).mode, '--offline')
  assert.throws(() => parseArguments(['--local', '--offline']))
  assert.doesNotThrow(() => validateMode('--offline', main, 25565))
  assert.doesNotThrow(() => validateMode('--local', local, 25576))
  assert.doesNotThrow(() => validateMode('--online', online, 25565))
  assert.throws(() => validateMode('--offline', { ...main, mainOffline: false }, 25565))
  assert.throws(() => validateMode('--offline', main, 25576))
  assert.throws(() => validateMode('--offline', online, 25565))
  assert.throws(() => validateMode('--local', main, 25565))
  assert.throws(() => validateMode('--online', main, 25565))
})

test('local worker with 24 accounts does not auto-connect on startup and connects only requested bots', { timeout: 10000 }, async () => {
  const folder = await mkdtemp(path.join(os.tmpdir(), 'nocturne-local-24-test-'))
  const token = 'y'.repeat(40)
  const configPath = path.join(folder, 'config.local.json')
  const bridgePath = path.join(folder, 'bridge.json')
  const accounts = Array.from({ length: 24 }, (_, index) => 'BOT' + (index + 1))
  let polls = 0
  let verify
  let fail
  const done = new Promise((resolve, reject) => { verify = resolve; fail = reject })
  const server = http.createServer(async (request, response) => {
    try {
      const chunks = []
      for await (const chunk of request) chunks.push(chunk)
      const { bots } = JSON.parse(Buffer.concat(chunks))
      assert.equal(bots.length, 24)
      assert.ok(bots.every(bot => bot.connected === false && bot.error === null))
      polls++
      response.setHeader('content-type', 'application/json')
      if (polls < 4) {
        response.end('{"commands":[]}')
      } else if (polls === 4) {
        response.end(JSON.stringify({ commands: [{ id: 'disconnect-bot1', name: 'BOT1', kind: 'disconnect' }] }))
      } else {
        assert.equal(bots.find(bot => bot.name === 'BOT1')?.ack, 'disconnect-bot1')
        assert.ok(bots.every(bot => bot.connected === false))
        response.end('{"commands":[]}')
        verify()
      }
    } catch (error) {
      response.end()
      fail(error)
    }
  })
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  let worker
  let timeout
  try {
    await writeFile(configPath, JSON.stringify({ minecraftPort: 25576, bridgeFile: 'bridge.json', accounts }))
    await writeFile(bridgePath, JSON.stringify({ port: server.address().port, token, localOffline: true, minecraftPort: 25576 }))
    worker = spawn(process.execPath, [path.join(__dirname, 'nocturne-bots.cjs'), '--local', configPath], { windowsHide: true })
    const stopped = once(worker, 'exit').then(([code]) => { throw new Error('Worker exited prematurely: ' + code) })
    const deadline = new Promise((resolve, reject) => {
      timeout = setTimeout(() => reject(new Error('Local worker poll timed out.')), 6000)
    })
    await Promise.race([done, stopped, deadline])
  } finally {
    clearTimeout(timeout)
    if (worker && worker.exitCode == null) worker.kill()
    server.closeAllConnections()
    await new Promise(resolve => server.close(resolve))
    await unlink(configPath).catch(() => {})
    await unlink(bridgePath).catch(() => {})
    await rmdir(folder)
  }
})

test('BotClient supports repeated connect/disconnect cycles, early cancellation and stale event isolation', async () => {
  const created = []
  const bot = new BotClient('BOT1', 25576, 'unused', {
    localOffline: true,
    logger: { log () {}, error () {} },
    createClient (configuration) {
      const client = new EventEmitter()
      client.state = 'play'
      client.socket = { open: true }
      client.write = () => {}
      client.end = () => {
        client.socket = null
        client.emit('end', 'closed')
      }
      client.configuration = configuration
      created.push(client)
      return client
    }
  })

  // Cycle 1: cancel before receiving position, then reconnect immediately without throwing.
  bot.execute({ id: 'c1', kind: 'connect' })
  assert.equal(created.length, 1)
  const cancelledClient = created[0]
  bot.execute({ id: 'd1', kind: 'disconnect' })
  assert.equal(bot.status().connected, false)
  assert.equal(bot.status().error, null)

  // Cycle 2: immediate reconnect succeeds even if stale events fire on the old detached client.
  bot.execute({ id: 'c2', kind: 'connect' })
  assert.equal(created.length, 2)
  assert.equal(bot.status().error, null)
  const secondClient = created[1]
  cancelledClient.emit('open_window', { windowId: 99, windowTitle: { text: 'Ancien menu' } })
  cancelledClient.emit('kick_disconnect', { reason: { text: 'Ancienne erreur' } })
  assert.equal(bot.status().windowId, null)
  assert.equal(bot.status().error, null)

  secondClient.emit('position', { teleportId: 1, x: 0, y: 65, z: 0, yaw: 0, pitch: 0 })
  assert.equal(bot.status().connected, true)

  // Cycle 3: normal disconnect followed by reconnect.
  bot.execute({ id: 'd2', kind: 'disconnect' })
  assert.equal(bot.status().connected, false)
  bot.execute({ id: 'c3', kind: 'connect' })
  assert.equal(created.length, 3)
  created[2].emit('position', { teleportId: 2, x: 0, y: 65, z: 0, yaw: 0, pitch: 0 })
  assert.equal(bot.status().connected, true)
  bot.disconnect()
})
