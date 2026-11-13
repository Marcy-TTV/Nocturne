const { runScenario } = require('./test-game-runner.cjs')

async function main() {
  const slot = Number(process.argv[2] ?? 6)
  const players = Number(process.argv[3] ?? 6)
  console.log(`Démarrage du test pour preset slot ${slot} (${players} joueurs)...`)
  const result = await runScenario({ presetSlot: slot, expectedPlayers: players, timeoutMs: 360000 })
  console.log('\nRÉSULTAT FINAL DU SCÉNARIO :', JSON.stringify({
    success: result.success,
    winner: result.winner,
    titlesCount: result.titles.length,
    chatMessagesCount: result.chatMessages.length
  }, null, 2))
}

main().catch(err => {
  console.error('\nERREUR DU SCÉNARIO :', err)
  process.exit(1)
})
