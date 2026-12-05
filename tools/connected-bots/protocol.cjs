const { existsSync } = require('node:fs')
const { createRequire } = require('node:module')
const path = require('node:path')

const VERSION = '26.3'
const protocolRequire = createRequire(require.resolve('minecraft-protocol'))
const registryEntry = protocolRequire.resolve('minecraft-data')
const generated = require(path.join(path.dirname(registryEntry), 'data.js'))
const dataRoot = path.join(__dirname, 'node_modules', 'minecraft-data', 'data')
const paths = require(path.join(dataRoot, 'dataPaths.json')).pc[VERSION]

// The pinned 26.3 data is newer than the npm registry data used by the protocol package.
generated.pc[VERSION] = Object.fromEntries(Object.entries(paths).map(([key, folder]) => {
  const file = path.join(dataRoot, folder, key)
  return [key, existsSync(file + '.json') ? require(file + '.json') : file + '.yml']
}))
// 26.3 encloses this NBT payload in a VarInt length. Keep this patch until the pinned data is updated.
generated.pc[VERSION].protocol.types.packet_common_custom_click_action[1][1].type = 'ByteArray'

const nbt = protocolRequire('prismarine-nbt')
const minecraft = require('minecraft-protocol')

class MinecraftClient extends minecraft.Client {
  once (event, listener) {
    // Replace the dependency's automatic acceptance with an explicit operator choice.
    if (event === 'code_of_conduct') return this
    return super.once(event, listener)
  }
}

function plainText (component) {
  if (component == null) return ''
  if (typeof component === 'string') return component
  if (Array.isArray(component)) return component.map(plainText).join('')
  if (component.type && Object.hasOwn(component, 'value')) return plainText(nbt.simplify(component))
  // Minecraft wraps scalar children in mixed NBT lists with an empty key.
  if (Object.hasOwn(component, '') && Object.keys(component).length === 1) return plainText(component[''])
  return plainText(component.text ?? component.translate) + plainText(component.extra)
}

module.exports = { VERSION, minecraft, MinecraftClient, plainText }
