// Rebuild the offline design catalogue from the reviewed Markdown documents.
// No game sources, dependencies, downloaded rulebooks or private files are read.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.dirname(fileURLToPath(import.meta.url));
const read = file => fs.readFileSync(path.join(root, file), 'utf8').replace(/^\uFEFF/, '');
const write = (file, value) => fs.writeFileSync(path.join(root, file), value, 'utf8');
const rows = file => read(file).split(/\r?\n/).filter(l => l.startsWith('| ')).map(l => l.split('|').slice(1, -1).map(c => c.trim()));
const clean = s => s.replace(/\*\*/g, '').replace(/`/g, '');
const norm = s => clean(s).normalize('NFD').replace(/\p{Diacritic}/gu, '').replace(/[’',]/g, '').toLowerCase();
const roleRows = rows('catalogue.md').filter(c => /^R\d{2}$/.test(c[0]));
const interactions = rows('interactions.md').filter(c => /^INT-\d{3}$/.test(c[0])).map(c => ({id:c[0], title:clean(c[1]), rule:clean(c[2]), consequence:clean(c[3])}));
const fixtures = rows('interactions.md').filter(c => /^FX-\d{2} /.test(c[0])).map(c => ({id:c[0].slice(0,5), title:clean(c[0]), given:clean(c[1]), when:clean(c[2]), then:clean(c[3])}));
const contracts = rows('validation-plan.md').filter(c => /^R\d{2}$/.test(c[0]));
const traceRows = rows('validation-plan.md').filter(c => /^INT-\d{3}$/.test(c[0]));
const experience = rows('experience.md');
const sourceRows = rows('sources.md').filter(c => /^S\d{2}$/.test(c[0]));
const sources = sourceRows.map(c => ({id:c[0], title:clean(c[1]).replace(/\[([^\]]+)\]\([^)]+\)/g, '$1'), url:/\]\((https:[^)]+)\)/.exec(c[1])?.[1], access:clean(c[2]), limits:clean(c[3])}));
const decisions = JSON.parse(read('arbitrages.json')).decisions;
const refs = {
  R01:[31,49,50,51], R02:[1,7,9,10,11,24,25,41,49,50,51], R03:[9,11,12,15,21,45,50],
  R04:[1,4,5,6,11,12,21,33,41,44,50], R05:[1,2,3,4,7,8,44,50], R06:[5,12,15,31,32,33,37,49,50],
  R07:[11,17,18,20,31,32,46,49,50], R08:[30,39,52], R09:[9,15,24,25,41,49], R10:[2,11,31,45],
  R11:[13,14,46,50], R12:[5,11,12,16,34,35,50], R13:[4,5,6,8,12,25,32,44], R14:[35,36,37,50],
  R15:[10,12,18,19,21,40,47,49], R16:[28,29,30,38,52], R17:[9,11,45,49], R18:[9,23,24,45,50],
  R19:[9,23,24,45,50], R20:[9,11,15,21,26], R21:[9,11,26,27,45], R22:[12,33,34,35,36,37,46,49,50],
  R23:[1,12,23,26,28,32,44,49], R24:[1,9,24,25,28,41,44], R25:[4,7,8,9,10,18,19,22,27,41,42,44,48,49],
  R26:[16,17,18,19,20,21,22,23,31,38,39,48,50], R27:[12,14,15,21,23,33,42,51], R28:[9,23,24,25,46,49,50],
  R29:[9,23,24,25,46,49,50], R30:[32,37,46,49], R31:[10,12,23,48,49], R32:[12,21,39,40,50],
  R33:[1,11,12,15,31,32,41,44,45,49,50], R34:[9,11,12,31,42,44,45,49,50], R35:[1,11,12,16,34,43,44,45,50],
  R36:[9,11,12,15,16,21,41,42,43,44,45,50,51]
};
const collector = new Set([1,2,3,4,6,7,10,12,14,21,22,26,27,33,34,35,36]);
const camps = {R02:'Meute',R24:'Meute',R25:'Meute',R36:'Meute',R09:'Solitaire',R15:'Solitaire',R30:'Solitaire',R31:'Solitaire',R11:'Variable',R26:'Variable',R28:'Variable',R29:'Variable'};
const aliases = {'gitane sans philtre':'gitane sans philtre'};
const roles = roleRows.map(c => {
  const number = Number(c[0].slice(1));
  const match = experience.find(e => norm(e[0]) === (aliases[norm(c[1])] || norm(c[1])));
  if (!match) throw new Error('Missing Minecraft experience for '+c[0]+' '+c[1]);
  const contract = contracts.find(e => e[0] === c[0]);
  if (!contract) throw new Error('Missing contract '+c[0]);
  return {id:c[0], name:clean(c[1]), camp:camps[c[0]] || 'Village', victory:clean(c[2]), power:clean(c[3]), source:clean(c[4]), present:number<=9, collector:collector.has(number), new25:number>=33, seats:number===18?2:number===19?3:1, minecraft:clean(match[1]), privacy:clean(match[2]), assets:clean(match[3]), tests:clean(contract[2]), interactions:refs[c[0]].map(n=>'INT-'+String(n).padStart(3,'0'))};
});
function expectIds(items, prefix, size, digits) {
  const ids=items.map(x=>x.id);
  if (ids.length !== size || new Set(ids).size !== size) throw new Error('Wrong count '+prefix);
  for(let n=1;n<=size;n++) if(!ids.includes(prefix+String(n).padStart(digits,'0'))) throw new Error('Missing '+prefix+n);
}
expectIds(roles,'R',36,2); expectIds(interactions,'INT-',52,3); expectIds(fixtures,'FX-',15,2);
for (const role of roles) for (const id of role.interactions) if (!interactions.some(i=>i.id===id)) throw new Error('Broken interaction '+id);
for (const interaction of interactions) if (!roles.some(r=>r.interactions.includes(interaction.id))) throw new Error('Orphan '+interaction.id);
const md = [
 '# Arbitrages de gameplay V10',
 'Statut : **propositions non approuvées**. Les deux profils **Classique Nocturne V9.1** et **Thiercelieux** sont acquis. L’architecture, le Journal, la pagination, les ressources originales et le retour sûr au lobby après crash sont des choix techniques dans le périmètre, pas des arbitrages supplémentaires.',
 'Les huit choix ci-dessous sont les seuls accords de gameplay demandés. Un report bloque le rôle ou la composition concernés. Les faits explicitement vérifiés dans le livret français des 25 ans ne sont plus soumis à arbitrage.',
 ...decisions.flatMap(d=>['## '+d.id+' — '+d.title, '**Recommandation :** '+d.recommendation, ...d.details, '**Alternative :** '+d.alternative, '**Traçabilité :** '+d.references+'. **Dépendance :** '+d.blocks]),
 '## Validation et périmètre',
 'Le [catalogue interactif](catalogue.html) permet de lire, annoter et exporter les choix. Il ne transmet rien. Un clic ou fichier exporté n’autorise pas le développement ; seul un accord communiqué au mainteneur le fera. Le [plan versionné](plan/index.html) conserve la Vision mot pour mot et le premier lot proposé (Ancien/Idiot/Bouc). Les autres lots restent conditionnels aux accords et preuves détaillés.',
 'Aucun code de jeu, nouvelle dépendance, build V10, push ou changement de main. Ce fichier est généré depuis [arbitrages.json](arbitrages.json) par [build-catalogue.mjs](build-catalogue.mjs).'
].join('\n\n')+'\n';
write('decisions.md',md);
const data = {revision:3,date:'2026-12-05',base:'dd895a04c460dfe69908a428813c6f01f610d7e4',roles,interactions,fixtures,sources,decisions, trace:traceRows.map(c=>c.map(clean))};
write('catalogue.html',read('catalogue.template.html').replace('<!-- CATALOGUE_DATA -->','<script id="catalogue-data" type="application/json">'+JSON.stringify(data).replace(/</g,'\\u003c')+'</script>'));

const plan=JSON.parse(read('plan/review.json'));
plan.revision=3;
plan.title='Nocturne V10 — conception harmonisée';
plan.summary='36 personnages et 52 interactions harmonisés avec le livret français des 25 ans ; Classique V9.1 et Thiercelieux conservés.';
plan.scope='Validation de la conception et des conventions retenues ; premier lot jouable proposé après accord explicite : compatibilité, Ancien, Idiot et Bouc. Les autres rôles attendent leurs conventions et preuves propres. Cette livraison ne commence aucune implémentation.';
plan.decisions=[
 {id:'profiles',label:'Deux profils conservés',value:'Classique V9.1 inchangé et Thiercelieux distinct.',source:'user',editable:false,rationale:'Exigence confirmée dans les demandes de reprise ; elle ne réclame plus un arbitrage.',affects:['step:1','check:1'],options:[]},
 ...decisions.map(d=>({id:d.id,label:d.id+' — '+d.title,value:d.recommendation,source:'agent',editable:true,rationale:d.recommendation+' Traçabilité : '+d.references+'. '+d.blocks,affects:['step:1','step:2','check:2','check:3'],options:[{value:d.recommendation,label:'Recommandation',impact:d.blocks},{value:d.alternative,label:'Alternative',impact:'Réviser les conventions et leurs scénarios avant le lot concerné.'},{value:'Reporter ce choix et bloquer les compositions concernées.',label:'Reporter',impact:'Les autres lots compatibles peuvent être validés séparément.'}]}))
];
plan.next_steps=[
 {title:'Confirmer les seules conventions de gameplay',detail:'Choisir D01–D08 dans le catalogue, ou préciser les reports. Le référentiel français 25 ans est déjà lu ; aucune nouvelle recherche ne remplace ces arbitrages.'},
 {title:'Premier lot après autorisation explicite',detail:'Ancien, Idiot et Bouc, compatibilité Classique V9.1, causes et réactions minimales. Code, JAR et tests seulement après validation du propriétaire.'},
 {title:'Éprouver les vrais parcours Minecraft',detail:'Recette isolée Paper, vues privées, interruptions et essai humain ; aucune refonte des GUI, de l’audio, des cinématiques ou de la carte.'},
 {title:'Avancer par familles de personnages',detail:'Lots 2–5 : voisinage, transformations, objectifs et nouveautés ; chaque interaction a une attente sourcée ou une convention approuvée.'},
 {title:'Modules et rôles physiques selon arbitrages',detail:'Petite Fille selon protocole à éprouver ; Village et Spiritisme optionnels selon D07. Les textes exacts Spiritisme restent une dépendance avant Gitane.'},
 {title:'Vérifier jusqu’à 24 clients puis entre amis',detail:'JAR exact, tests déterministes et Paper ; observation humaine distincte pour rythme et compréhension. Aucune publication ou fusion dans main autorisée.'}
];
plan.risks=[
 'Livret français 25 ans direct éditeur S14 vérifié ; pages Asmodee lues précédemment via Jina après refus direct. Aucun accès externe répété dans cette reprise.',
 'Les croisements interextensions ne reçoivent pas tous une réponse officielle ; les conventions sont proposées, pas approuvées.',
 'Textes complets des cartes Spiritisme encore non vérifiés ; module Gitane bloqué à cette dépendance, sans pouvoir inventé.',
 'Petite Fille : direction d’aperçu risqué à éprouver dans Minecraft avant disponibilité. Équilibre et rythme des compositions non démontrés.',
 'Aucun test de jeu V10 exécuté. Les vérifications du catalogue sont des contrôles documentaires et navigateur.'
];
plan.boundaries=[
 'Classique V9.1, Thiercelieux distinct et Vision utilisateur préservés.',
 'Les choix enregistrés localement ou exportés ne constituent pas un accord communiqué au mainteneur.',
 'Après approbation explicite du lot 1 seulement : code de jeu, compilation et preuves. Aucun autre lot sans ses conventions.',
 'Aucun changement de main, push, achat, service payant, intelligence de bot ou ressource propriétaire redistribuée.',
 'Aucune carte, piste, cinématique ou GUI V9.1 modifiée pendant cette conception.'
];
plan.open_questions=[]; // Editable decisions above remain proposals; no approval has been recorded.
plan.inspirations=[plan.inspirations[0],{title:'25 ans — livret français officiel',url:sources.find(s=>s.id==='S14').url,checked:'2026-12-04',observation:'17 identités, quatre nouveautés ; fenêtres et exceptions établies par le livret français téléchargé directement lors de la recherche conservée.',lesson:'Versionner les règles, distinguer les faits des conventions interextensions et garder des audiences précises.',difference:'Nocturne conserve ses assets, son village et son Journal ; aucun livret ni dessin officiel redistribué.'}];
plan.development={purpose:'proposal',stage:'idea',updated:'2026-12-05',summary:'Conception harmonisée, catalogue interactif et contrats de validation documentaire finalisés. Aucune implémentation de jeu.',next:'Décider les conventions retenues et autoriser explicitement le lot souhaité ; sinon conception seule.',change_note:'Révision 3 : relecture indépendante finale, audience Colosse, vérification Chrome et sources inchangées. Révisions 1 et 2 archivées intactes.',approved_plan:null,milestones:[{title:'Catalogue et conception harmonisés',status:'done',detail:'36 personnages et 52 obligations, sources S14 et revue indépendante.',evidence:'docs/v10/catalogue.md, interactions.md, validation-plan.md et reviews/independent-review.md ; contrôles documentaires et navigateur uniquement.'},{title:'Lot 1',status:'planned',detail:'Ancien, Idiot et Bouc après accord explicite.',evidence:null},{title:'Catalogue jouable',status:'planned',detail:'Lots par familles puis vérification jusqu’à 24 clients et essais humains.',evidence:null}]};
write('plan/review.json',JSON.stringify(plan,null,2)+'\n');
console.log(JSON.stringify({roles:roles.length,collector:roles.filter(r=>r.collector).length,interactions:interactions.length,fixtures:fixtures.length,sources:sources.length,decisions:decisions.length,revision:data.revision}));
