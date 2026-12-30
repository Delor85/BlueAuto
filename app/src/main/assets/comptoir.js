/* BIR 0.0.1 — same command engine, one counter per account. ES5 for Marshmallow. */
(function(w,d){
'use strict';
var B=w.AndroidBridge,D=w.BirDomain,L=w.BirLive,api=w.BlueMagicNative,conf={},lang='fr',view='home',legacy='',privateView=false,
    owner=false,supervisor=false,mock=false,manager=false,role='',profile='',now=Date.now,drawTimer,policy=null,sims=null,
    rooms={},scope='',pending={},draft={},selected='',filter='',admin={},lastRead=0,search='',msg='',lastView='',teamKey='',receipt='',lastRefresh=0;
function id(k){return d.getElementById(k);}
function val(k){return id(k)?id(k).value.trim():'';}
function tr(fr,en){return lang==='en'?en:fr;}
function esc(x){return String(x==null?'':x).replace(/[&<>"']/g,function(ch){return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch];});}
function number(x){return String(x).replace(/\B(?=(\d{3})+(?!\d))/g,' ');}
function f(x){return x==null||x===''||!isFinite(Number(x))?'—':privateView?'••••':number(x)+' F';}
function phone(x){return x?'••• '+String(x).slice(-3):'—';}
function date(t){var n=new Date(t);if(!t||!isFinite(n.getTime()))return '—';function pad(x){return ('0'+x).slice(-2);}
  return pad(n.getDate())+'/'+pad(n.getMonth()+1)+' · '+pad(n.getHours())+':'+pad(n.getMinutes());}
function btn(act,label,cl,arg){return '<button type="button" class="'+(cl||'')+'" data-do="'+esc(act)+'" data-key="'+esc(arg)+'">'+esc(label)+'</button>';}
function go(k,fr,en,cl){return btn('go',tr(fr,en),cl,k);}
function nat(k,fr,en,cl){return btn('device',tr(fr,en),cl,k);}
function tool(tab,fr,en,anchor){return btn('legacy',tr(fr,en),'line',tab+'|'+(anchor||''));}
function card(s,cl){return '<section class="bc-card '+(cl||'')+'">'+s+'</section>';}
function split(a,b){return '<div class="bc-pair"><div>'+a+'</div><div>'+b+'</div></div>';}
function title(t){return '<h2>'+esc(t)+'</h2>';}
function note(t,kind){return '<p class="'+(kind||'')+'">'+esc(t)+'</p>';}
function input(k,t,type,max,value){return '<label for="'+k+'">'+esc(t)+'</label><input autocomplete="off" type="'+(type||'text')+'" id="'+k+'" maxlength="'+(max||90)+'" value="'+esc(value)+'">';}
function code(n){return n.official_node_code||n.node_code||'—';}
function cfg(){return JSON.parse(B.getConfiguration()||'{}');}
function account(c){return [c.profile_id,c.node_code,c.role,c.mode,c.owner_admin_workspace,c.super_admin_workspace].join('/');}
function storage(){return 'bir001.policy.'+profile;}
function data(){return L.data();}
function nodes(){return (data().dashboard||{}).nodes||[];}
function tree(){return D.network(conf,nodes(),now());}
function own(){return nodes().filter(function(n){return D.same(n,conf.node_code);})[0]||{};}
function direct(key){return tree().filter(function(x){return x.direct&&D.same(x.node,key);})[0];}
function policyChild(key){
  if(!manager||!policy||!D.same(conf,policy.node_code)||now()-policy.at>86400000||now()<policy.at)return null;
  var row=direct(key), children=policy.children||[];
  return children.filter(function(c){return (D.same(c,key)||row&&D.same(row.node,c.node_code))&&(!row||!row.node.phone_number||row.node.phone_number===c.phone_number);})[0]||null;
}
function rate(key){var item=policyChild(key);return item&&D.quote(1,item.effective_rate_bps)?Number(item.effective_rate_bps):null;}
function matchesChild(key,p){var item=policyChild(key),row=direct(key);
  return !!item&&D.same(conf,p.executor_node_code)&&!!item.phone_number&&item.phone_number===p.target_phone&&
    (D.same(item,p.target_node_code)||!!(row&&D.same(row.node,p.target_node_code)));}
function message(t){msg=t||'';if(id('bc-message')){id('bc-message').textContent=msg;id('bc-message').hidden=!msg;}}
function allowRetail(p,a){var risk=D.risk(data().commands,conf,p,a,now());
  if(risk==='blocked'){message(tr('Vente identique en attente ou incertaine. Vérifiez la fiche avant de poursuivre.','An identical sale is pending or uncertain. Check the receipt first.'));w.alert(msg);return false;}
  return !risk||w.confirm(tr('Même vente confirmée depuis moins de 2 minutes. Faire une nouvelle vente ?','An identical sale was confirmed in the last 2 minutes. Make a new sale?'));}
function request(name,payload){
  if(pending[name])return;
  var key=String(now())+'_'+Math.random().toString(36).slice(2);
  pending[name]=key; payload=payload||{};payload._counter=key;
  message(tr('Lecture en cours…','Working…'));
  try{B.platformAction(name,JSON.stringify(payload));}catch(e){delete pending[name];message(tr('Service indisponible.','Service unavailable.'));return;}
  w.setTimeout(function(){if(pending[name]===key){delete pending[name];message(tr('Réponse absente. Vérifiez avant de recommencer.','No reply. Verify before trying again.'));}},45000);
}
function cachePolicy(a){
  if(!a.error&&a.children&&D.same(conf,a.node_code)){
    policy={children:a.children,node_code:a.node_code,at:now()};
    try{localStorage.setItem(storage(),JSON.stringify(policy));}catch(e){}
  }
}
function response(a){
  var name=a._action;if(!pending[name]||pending[name]!==a._counter)return;delete pending[name];
  if(a.error){message((a.message||tr('Service indisponible','Service unavailable')).slice(0,200));return;}
  message('');
  if(/^commission_/.test(name)){cachePolicy(a);if(view==='supply'){fillChildren();quote();return;}}
  else if(name==='bir_stock'||name==='bir_assign'){sims=a.stock||[];if(name==='bir_assign')selected='';}
  else if(name==='shadow_enroll'){message(tr('Enregistrement confirmé.','Registration confirmed.'));selected='';L.refresh();request('bir_stock');}
  else if(/^bir_/.test(name)){rooms[a.scope]=a;if(name==='bir_post')delete draft[a.scope];}
  else admin[name]=a;
  if((view==='stock'&&/^(bir_stock|bir_assign|shadow_enroll)$/.test(name))||(view==='forum'&&a.scope===scope)||(view==='desk'&&/^(owner_|mercenary_)/.test(name)))render();
}
function status(q){
  var key=q.state||q.local_state;
  return ({SUCCEEDED:tr('Confirmée par Blue','Confirmed by Blue'),UNKNOWN:tr('Issue inconnue','Outcome unknown'),FAILED:tr('Échec','Failed'),BLOCKED:tr('Bloquée','Blocked'),CANCELLED:tr('Annulée','Cancelled'),EXPIRED:tr('Expirée','Expired'),PENDING:tr('En file','Queued'),AWAITING_PIN:tr('Validation PIN','PIN step'),AWAITING_RESULT:tr('Réponse attendue','Awaiting result')})[key]||tr('En cours','In progress');
}
function task(q){
  if(q.operation==='RETAIL_TRANSFER')return tr('Vente','Sale');
  if(q.operation==='DISTRIBUTION_TRANSFER')return D.same(conf,q.target_node_code)?tr('Achat','Purchase'):tr('Approvisionnement','Supply');
  return ({BALANCE_OWN:tr('Mon solde','My balance'),BALANCE_CHILD:tr('Solde enfant','Child balance'),HISTORY_LAST5:tr('Historique','History')})[q.operation]||q.operation||tr('Commande','Order');
}
function uncertain(q){return q.state==='UNKNOWN';}
function waiting(q){return !/^(SUCCEEDED|FAILED|CANCELLED|BLOCKED|UNKNOWN|EXPIRED|REJECTED)$/.test(q.state);}
function list(items){
 return items.map(function(q){
   return '<button class="bc-ticket" data-do="proof" data-key="'+esc(q.public_id)+'"><span><strong>'+esc(task(q))+' · '+esc(phone(q.target_phone))+'</strong><small>'+esc(date(q.completed_at||q.created_at))+'</small></span><span><strong>'+esc(f(q.amount))+'</strong><small class="'+(q.state==='SUCCEEDED'?'ok':'warn')+'">'+esc(status(q))+' ›</small></span></button>';
 }).join('')||note(tr('Aucune opération à afficher.','No matching orders.'));
}
function stateFact(fact){return ({recent:tr('Preuve récente','Recent evidence'),estimate:tr('À certifier','Unverified'),old:tr('À actualiser','Stale'),missing:tr('À consulter','Not checked')})[fact.state];}
function robot(){
 var n=own();
 if(conf.mode==='ROBOT'){
   if(conf.pin_blocked)return tr('PIN bloqué','PIN blocked');
   if(!conf.sim_verified)return tr('Vérifier la SIM','Verify SIM');
   if(!conf.accessibility_enabled||!conf.accessibility_connected)return tr('Accessibilité à vérifier','Check accessibility');
   if(!conf.pin_configured)return tr('Configurer le PIN','Set PIN');
   return conf.robot_enabled?tr('Robot démarré','Robot started'):tr('Robot arrêté','Robot stopped');
 }
 if(!n.robot_devices||!n.robot_last_seen_at&&!n.robot_last_telemetry_at)return tr('Robot non confirmé','Robot unconfirmed');
 if(n.robot_stale||now()-Date.parse(n.robot_last_telemetry_at||n.robot_last_seen_at)>180000)return tr('Robot à vérifier','Check Robot');
 return n.robot_enabled&&n.robot_accessibility_connected?tr('Robot en ligne','Robot online'):tr('Robot vu récemment','Robot seen recently');
}
function recentSales(){
 return data().commands.filter(function(q){return D.same(conf,q.executor_node_code)&&q.state==='SUCCEEDED'&&/^(RETAIL|DISTRIBUTION)_TRANSFER$/.test(q.operation);});
}
function day(t){return Math.floor((Date.parse(t)+3600000)/86400000);}
function home(){
 var n=own(),fact=D.facts(n,now()),q=data().commands,bad=q.filter(uncertain),active=q.filter(waiting),
     exact=fact.state==='recent',sales=recentSales(),dayData=(data().dashboard||{}).today,
     today=dayData&&day(dayData.at)===day(new Date())?dayData:null,
     partial=sales.filter(function(x){return day(x.completed_at||x.updated_at)===day(new Date());}).reduce(function(a,x){return a+Number(x.requested_base_amount||x.amount||0);},0),
     duration=D.advice(sales,exact?fact.amount:null);
 if(!conf.node_code)return card(title(tr('Bienvenue sur BIR','Welcome to BIR'))+nat('openAccounts','Choisir un compte','Choose account','primary')+nat('openManagement','Configurer BIR','Set up BIR'));
 return card('<div class="bc-row"><span>'+tr('Crédit Blue','Blue balance')+'</span>'+btn('privacy',privateView?tr('Afficher','Show'):tr('Masquer','Hide'),'ghost')+'</div>'+
   '<div class="bc-large">'+(exact?f(fact.amount):'—')+'</div><small>'+stateFact(fact)+' · '+date(fact.time)+'</small>'+
   split('<small>'+(today?tr('Vendu ce jour','Sold today'):tr('Ventes du jour visibles','Visible sales today'))+'</small><strong>'+f(today?today.sales:partial)+'</strong>',
   '<small>'+tr('Disponible hors réserves','After reservations')+'</small><strong>'+f(exact?n.available_balance:null)+'</strong>')+
   btn('balance',tr('Consulter mon solde','Check my balance'),'ghost'),'hero')+
   split(manager?go('supply','Approvisionner','Supply','primary'):go('sale','Vendre','Sell','primary'),role==='DAE'?go('stock','Mes SIM','My SIMs'):go('buy','Acheter','Buy'))+
   card(go('robot',robot(),robot(),'line')+
    note(active.length+tr(' en cours · ',' in progress · ')+bad.length+tr(' à vérifier',' to verify'),bad.length?'warn':'')+
    (bad.length?btn('proof',tr('Vérifier avant toute relance','Review before retrying'),'attention',bad[0].public_id):'')+
    (duration!==null&&duration<12?note(tr('Autonomie estimée sur les dernières ventes','Estimated cover based on recent sales')+' · '+duration+' h','warn'):'')+
    (conf.offline_pending_events?note(conf.offline_pending_events+tr(' événements à synchroniser',' events waiting for sync')):''))+
    title(tr('Dernières opérations','Recent orders'))+card(list(q.slice(0,3))+go('track','Tout le suivi','All orders','line'))+
    (!today?note(tr('Sous-total des commandes visibles sur ce téléphone. Le bilan complet dépend de la synchronisation.','Subtotal of orders visible on this phone. Full totals require synchronization.')):'');
}
function track(){
 var items=data().commands.filter(function(q){return (!filter||filter==='risk'&&(uncertain(q)||waiting(q))||q.state===filter)&&(!search||[q.public_id,q.target_phone,q.operator_transaction_id,q.target_node_code].join(' ').toLowerCase().indexOf(search.toLowerCase())>=0);});
 return title(tr('Suivi des opérations','Track orders'))+card(input('bc-search',tr('Numéro, client ou référence','Number, customer or reference'),'search',64,search)+
 '<div class="bc-row">'+btn('filter',tr('Tout','All'),'mini','')+btn('filter',tr('En attente','Open'),'mini','risk')+btn('filter',tr('Réussies','Success'),'mini','SUCCEEDED')+'</div>'+
 list(items))+tool('support','File complète et annulation','Full queue and cancellation')+tool('reports','Journaux et rapprochement','Ledger and reconciliation');
}
function proof(){
 var q=data().commands.filter(function(x){return x.public_id===receipt;})[0];
 if(!q)return go('track','Retour au suivi','Return to orders');
 var ok=q.state==='SUCCEEDED',unknown=uncertain(q);
 return title(tr('Fiche de vérité','Transaction evidence'))+card(title(task(q)+' · '+f(q.amount))+note(status(q),ok?'ok':'warn')+
 note('#'+q.public_id+' · '+date(q.completed_at||q.updated_at||q.created_at))+
 note(tr('Destinataire','Recipient')+' · '+(q.target_node_code||'')+' '+phone(q.target_phone))+
 (q.commission_amount?note(f(q.requested_base_amount)+' + '+f(q.commission_amount)+' = '+f(q.amount)):'')+
 note(tr('Référence Blue','Blue reference')+' · '+(q.operator_transaction_id||'—'))+
 (q.recipient_result_at&&ok?note(tr('Retour du destinataire enregistré','Recipient response recorded')+' · '+date(q.recipient_result_at),'ok'):
   /TRANSFER/.test(q.operation)?note(tr('Réception chez le bénéficiaire non vérifiée séparément.','Recipient delivery has no independent confirmation.')):'')+
 note(unknown?tr('Ne renvoyez rien. Comparez la référence et les dernières opérations Blue.','Do not resend. Compare the reference with Blue history.'):waiting(q)?tr('La commande est en cours. Attendez le résultat.','Order in progress. Wait for the result.'):ok?tr('Conservez la référence pour toute réclamation.','Keep the reference for any claim.'):tr('Consultez le motif et vérifiez le débit avant de réessayer.','Check the reason and verify the debit before retrying.'))+
 btn('history',tr('Dernières opérations Blue','Latest Blue transactions'))+tool('support','Détails et assistance','Details and support'))+go('track','Retour au suivi','Back to tracking');
}
function children(){
 var targets=tree().filter(function(x){return x.direct;}).map(function(x){return x.node;});
 if(!targets.length&&policy&&D.same(conf,policy.node_code))targets=policy.children||[];
 return '<option value="">'+tr('Choisir un enfant','Select a child')+'</option>'+targets.map(function(n){
  return '<option value="'+esc(n.node_code)+'"'+(D.same(n,selected)?' selected':'')+'>'+esc(code(n)+' · '+(n.phone_number||'')+' '+(n.display_name||''))+'</option>';
 }).join('');
}
function fillChildren(){var el=id('bc-child');if(el){selected=el.value||selected;el.innerHTML=children();}}
function quote(){
 if(!id('bc-quote'))return;
 var a=val('bc-amount'),s=val('bc-child'),b=rate(s),q=D.quote(a,b);
 id('bc-quote').textContent=b===null?tr('Sélectionnez un enfant et vérifiez son taux.','Select a child and verify their rate.'):
 tr('Commission','Commission')+' '+number(b/100)+' %'+(q?' · '+number(q.base)+' + '+number(q.commission)+' = '+number(q.total)+' FCFA':'');
 id('bc-send').disabled=!q||!s;
}
function operations(){
 return title(tr('Opérations','Operations'))+card((manager?go('supply','Approvisionner un enfant','Supply a child','primary'):go('sale','Vendre du crédit','Sell airtime','primary'))+
 (role!=='DAE'?go('buy','Demander du crédit','Request airtime','line'):'')+btn('balance',tr('Consulter mon solde','Check my balance'),'line')+
 btn('history',tr('Dernières opérations Blue','Latest Blue transactions'),'line')+
 (manager?go('report','Soldes des enfants','Child balances','line'):'')+
 tool('flux','Test numéro et autres opérations','Number test and more actions'));
}
function form(){
 var sale=view==='sale',supply=view==='supply';
 return title(sale?tr('Vente de crédit','Sell airtime'):supply?tr('Approvisionner','Supply'):tr('Demander du crédit','Request airtime'))+
 card((sale?input('bc-phone',tr('Client Blue · 9 chiffres','Blue customer · 9 digits'),'tel',9):supply?
 '<label for="bc-child">'+tr('Bénéficiaire','Recipient')+'</label><select id="bc-child">'+children()+'</select>'+
 btn('rates',tr('Vérifier les taux','Check rates'),'mini')+note(policy?tr('Taux reçus','Rates received')+' · '+date(policy.at):tr('Taux indisponibles','Rates unavailable')):note(tr('Fournisseur','Supplier')+' · '+(conf.official_parent_node_code||conf.parent_node_code||'—')))+
 input('bc-amount',tr('Montant de base · FCFA','Base amount · FCFA'),'tel',9)+
 '<div class="bc-row">'+[500,1000,2000,5000].map(function(a){return btn('amount',number(a),'mini',a);}).join('')+'</div>'+
 (supply?'<div id="bc-quote" aria-live="polite"></div>':'')+
 '<button id="bc-send" type="button" class="primary" data-do="send">'+tr('Vérifier avant envoi','Review before sending')+'</button>'+
 note(tr('Chaque envoi exige une confirmation.','Every transfer requires confirmation.')))+go('ops','Retour aux opérations','Back to operations');
}
function submit(){
 var amt=val('bc-amount'),p=val('bc-phone'),child=val('bc-child');
 if(data().busy)return message(tr('Vérification en cours.','Checking order.'));
 if(!/^[1-9]\d{0,8}$/.test(amt))return message(tr('Montant entier requis.','Enter a positive whole amount.'));
 if(view==='sale'&&role==='POS'){
   if(!/^\d{9}$/.test(p))return message(tr('Saisissez les 9 chiffres du client.','Enter the 9 customer digits.'));
   id('retailAmount').value=amt;id('retailPhone').value=p;L.execute('retail-sale');
 }else if(view==='supply'&&manager&&D.quote(amt,rate(child))){
   id('childNode').value=child;id('childAmount').value=amt;L.execute('supply-child');
 }else if(view==='buy'&&role!=='DAE'){id('requestSupplyAmount').value=amt;L.execute('request-supply');}
}
function advice(r){
 if(r.fact.state!=='recent')return stateFact(r.fact);
 if(r.fact.low||r.fact.amount===0)return tr('À approvisionner','Replenish');
 if(r.node.robot_stale)return tr('Robot à vérifier','Check Robot');
 if(!r.node.android_devices)return tr('Sans appareil lié','No linked device');
 return tr('Preuve récente','Recent evidence');
}
function stockName(key){return (sims||[]).filter(function(n){return n.node_code===key;})[0];}
function report(){
 var rows=tree(),sum=D.summary(rows),snap=(data().dashboard||{}).generated_at;
 rows.sort(function(a,b){if(a.fact.state==='recent'&&b.fact.state==='recent')return a.fact.amount-b.fact.amount;return (a.fact.state==='recent'?1:0)-(b.fact.state==='recent'?1:0);});
 return title(tr('Soldes du réseau','Network balances'))+
 card(note(tr('Dernier relevé · ','Latest snapshot · ')+date(snap))+
 split('<small>'+tr('Solde récent cumulé','Recent balances')+'</small><strong>'+f(sum.total)+'</strong>','<small>'+tr('À contrôler','Need review')+'</small><strong>'+sum.unknown+' / '+rows.length+'</strong>')+
 note(tr('Le cumul exclut les soldes anciens ou sans preuve. Les cas à vérifier apparaissent en premier.','Stale and unverified balances are excluded. Review items appear first.'))+
 btn('refresh',tr('Relire les données','Refresh data'))+btn('audit',tr('Vérifier le réseau via Blue','Check network via Blue'),'line'))+
 '<div class="bc-scroll"><table><thead><tr><th>'+tr('Enfant','Child')+'</th><th>'+tr('Solde','Balance')+'</th><th>'+tr('Avis','Advice')+'</th></tr></thead><tbody>'+
 rows.map(function(r){
  var n=r.node,stock=stockName(n.node_code),name=stock?stock.assignee:n.display_name;
  return '<tr><td><b>'+esc(code(n))+'</b><small>'+esc(name||n.role)+' · '+esc(phone(n.phone_number))+'</small><small>'+esc(n.official_parent_node_code||n.parent_node_code)+'</small></td>'+
  '<td><b>'+f(r.fact.state==='recent'?r.fact.amount:null)+'</b><small>'+esc(date(r.fact.time))+'</small></td><td>'+esc(advice(r))+
  (r.direct?btn('check',tr('Vérifier','Check'),'mini',n.node_code)+btn('fund',tr('Créditer','Supply'),'mini',n.node_code):'')+'</td></tr>';
 }).join('')+'</tbody></table></div>'+(rows.length?'':note(tr('Aucun enfant visible.','No visible children.')))+tool('fleet','Détail de l’arborescence','Network tree');
}
function network(){
 return title(tr('Mon réseau','My network'))+card(go('report','Rapport du soir et soldes','Evening report and balances','primary')+
 go('stock','Inventaire SIM et Tchoronko','SIM inventory and Tchoronko','line')+go('forum','Forum du réseau','Network forum','line')+
 tool('config','Commissions et créances','Commissions and receivables','commission-default')+tool('fleet','Appareils, alertes et assistance','Devices, alerts and support'));
}
function stock(){
 var rows=sims||tree().filter(function(x){return x.direct;}).map(function(x){return x.node;});
 var s=stockName(selected),fields=s?note(code(s)+' · '+s.phone_number):input('bc-code',tr('Identifiant Camtel officiel','Official Camtel identifier'))+input('bc-sim',tr('Numéro Blue','Blue phone'),'tel',9);
 return title(tr('Parc commercial','Commercial SIMs'))+card(note(tr('Une SIM peut être suivie sans téléphone appairé et sans titulaire.','You can track a SIM without a paired phone or an assignee.'))+
 btn('stock',tr('Relire l’inventaire','Refresh inventory'))+
 '<div class="bc-scroll"><table><thead><tr><th>SIM</th><th>'+tr('Titulaire','Assignee')+'</th><th>'+tr('Action','Action')+'</th></tr></thead><tbody>'+
 rows.map(function(n){return '<tr><td>'+esc(code(n))+'<small>'+esc(privateView?phone(n.phone_number):n.phone_number)+'</small></td><td>'+esc((sims?n.assignee:n.display_name)||tr('Libre','Free'))+'<small>'+esc(n.zone)+' · '+((n.paired||n.android_devices)?tr('Liée','Paired'):tr('Fantôme','Shadow'))+'</small></td><td>'+
 (sims?btn('assign',tr('Affecter','Assign'),'mini',n.node_code):'')+btn('check',tr('Solde','Balance'),'mini',n.node_code)+'</td></tr>';}).join('')+
 '</tbody></table></div>')+
 (sims?card('<div id="bc-editor">'+title(s?tr('Affectation','Assignment'):tr('Ajouter une SIM','Add a SIM'))+fields+
 input('bc-name',tr('Nom ou vide si libre','Name or blank if available'),'text',90,s&&s.assignee)+input('bc-zone',tr('Secteur','Area'),'text',80,s&&s.zone)+
 btn('save',s?tr('Enregistrer','Save'):tr('Répertorier sans appairage','Register without pairing'),'primary')+
 (s?btn('assign',tr('Annuler','Cancel'),'mini',''):'')+'</div>'):note(tr('Inventaire étendu indisponible. Le réseau déjà enregistré reste consultable.','Extended inventory unavailable. Existing network entries remain visible.')))+
 tool('config','Tchoronko · autoriser un appairage','Tchoronko · authorize pairing','shadow-id');
}
function forum(){
 var a=rooms[scope],up=scope==='parent',label=up?(role==='POS'?'DSM':'DAE'):(role==='DAE'?'DSM':'PoS');
 return title(tr('Forum','Forum')+' · '+label)+
 card((role==='DSM'?split(btn('room',tr('Mon DAE','My DAE'),up?'primary':'','parent'),btn('room',tr('Mes PoS','My PoS'),!up?'primary':'','team')):'')+
 btn('room',tr('Actualiser cette discussion','Refresh this room'),'line',scope)+
 (!a?note(tr('Les messages nécessitent le service forum du réseau.','The network forum service is required.')):
 (a.link?btn('whatsapp',tr('Ouvrir le groupe WhatsApp officiel','Open official WhatsApp group'),'primary'):'')+
 (a.earlier?btn('earlier',tr('Messages précédents','Earlier posts'),'mini'):'')+
 ((a.posts||[]).map(function(p){return '<article><small>'+esc(p.author)+' · '+date(p.posted_at)+'</small><p>'+esc(p.message)+'</p>'+(a.moderator?btn('hide',tr('Masquer','Hide'),'mini',p.id):'')+'</article>';}).join('')||note(tr('Aucun message.','No posts.')))+
 note(tr('Tout le groupe lit vos messages. Aucun PIN, code USSD ni numéro client.','Everyone in the room can read your messages. Never share a PIN, USSD code or customer number.'))+
 input('bc-post',tr('Message au groupe','Group message'),'text',700,(draft[scope]||{}).text)+btn('post',tr('Publier','Post'),'primary')+
 (a.moderator?input('bc-link',tr('Invitation officielle WhatsApp','Official WhatsApp invitation'),'url',100,a.link)+btn('link',tr('Enregistrer le lien','Save link')):'')));
}
function robotPage(){
 return title(robot())+card(note(tr('Écran éteint ou verrouillage simple, le Robot peut demander le réveil. Avec un verrou sécurisé, déverrouillez vous-même.','The Robot can request wake-up for a sleeping screen or swipe lock. Unlock a secure lock yourself.'))+
 (conf.mode==='ROBOT'?nat('verifySim','Vérifier la SIM','Verify SIM','line')+nat('prepareRobotPermissions','Autorisations et accessibilité','Permissions and accessibility','line')+
 nat('openPinSettings','Configurer le PIN du Robot','Set Robot PIN','line')+nat('openBatteryOptimizationSettings','Veille et batterie','Sleep and battery','line')+
 (conf.robot_enabled?nat('stopRobot','Arrêter le Robot','Stop Robot'):nat('startRobot','Démarrer le Robot','Start Robot','primary')):btn('refresh',tr('Relire l’état à distance','Refresh remote status')))+
 tool('support','Diagnostics et récupération','Diagnostics and recovery')+tool('config','Paramètres du Robot','Robot settings'));
}
function desk(){
 var snap=admin.owner_snapshot||{}, alerts=snap.alerts||[], accounts=(admin.mercenary_list||{}).mercenaries||[], pilot=(admin.owner_distribution_command_center||{}).summary;
 if(mock)return title('MOCK · '+tr('Mercenaires','Mercenaries'))+card(note(tr('Simulation locale à 7,5 %. Les actions de gestion utilisent le vrai PoS dédié après confirmation.','Local simulation at 7.5%. Management actions use the assigned live PoS after confirmation.'))+
 input('bc-simulate',tr('Vente simulée · FCFA','Simulate sale · FCFA'),'tel',9)+'<div id="bc-simulated"></div>'+btn('fetch','Mercenaires','line','mercenary_list')+
 accounts.map(function(x){return note(x.display_name+' · '+f(x.virtual_balance)+' · '+(x.dedicated_pos_node_code||'—'));}).join('')+tool('flux','Comptes et ventes réelles','Accounts and live sales','merc-name')+tool('reports','Pilotage national','National overview'));
 return title(supervisor?'SUPER-ADMIN':'ADMIN')+card(btn('fetch',tr('État du parc','Fleet health'),'primary','owner_snapshot')+
 (snap.generated_at?note(date(snap.generated_at)+' · '+snap.nodes.length+tr(' comptes · ',' accounts · ')+snap.devices.length+tr(' appareils',' devices'))+
 title(alerts.length+tr(' alertes',' alerts'))+alerts.slice(0,15).map(function(a){return note(a.node_code+' · '+a.code,'warn');}).join(''):'')+
 btn('fetch',tr('Risque de rupture','Stock risks'),'line','owner_distribution_command_center')+
 (pilot?note(pilot.nodes+tr(' comptes · ',' accounts · ')+pilot.stockout_critical+tr(' stocks critiques · ',' critical balances · ')+pilot.stockout_watch+tr(' à surveiller',' to watch')):'')+
 tool('reports','Pilotage et rapprochement','Oversight and reconciliation')+tool('fleet','Assistance et Tchoronko','Assistance and Tchoronko')+
 tool('config',supervisor?'Audit et contrôles SUPER-ADMIN':'Contrôles ADMIN',supervisor?'Audit and SUPER-ADMIN controls':'ADMIN controls'));
}
function more(){
 return title(tr('Réglages et outils','Settings and tools'))+card(nat('openAccounts','Comptes et profils','Accounts and profiles','line')+
 nat('openManagement','Gestion de BIR','Manage BIR','line')+btn('lang',tr('English','Français'),'line')+
 (!owner&&!mock?go('robot','Robot, PIN et veille','Robot, PIN and sleep','line')+go('forum','Forum et WhatsApp','Forum and WhatsApp','line'):'')+
 tool('reports','Rapports et assistant','Reports and assistant')+tool('flux','Opérations avancées','Advanced actions')+tool('fleet','Réseau et appareils','Network and devices')+
 tool('support','Activité et aide','Activity and help')+tool('config','Configuration complète','All settings'))+note('Blue Infinity Retail · 0.0.1');
}
function render(){
 if(!id('bc-main'))return;
 var screens={home:home,ops:operations,proof:proof,track:track,network:network,report:report,stock:stock,forum:forum,more:more,robot:robotPage,sale:form,supply:form,buy:form,desk:desk},
     nav=owner||mock?[['desk',tr('Pilotage','Overview')],['more',tr('Outils','Tools')]]:[['home',tr('Accueil','Home')],['ops',tr('Opérer','Trade')],['track',tr('Suivi','Orders')],manager?['network',tr('Réseau','Network')]:['forum','Forum'],['more',tr('Plus','More')]],
     active=({sale:'ops',supply:'ops',buy:'ops',proof:'track',report:'network',stock:'network',robot:'more',forum:manager?'network':'forum'})[view]||view;
 var content=view==='legacy'?'':screens[view]();
 d.documentElement.lang=lang;
 id('bc-top').innerHTML='<img src="bir-logo.svg" alt="BIR">'+btn('device',(mock?'MOCK':supervisor?'SUPER-ADMIN':owner?'ADMIN':role+' · '+code(conf))+' ▾','ghost','openAccounts')+
  btn('lang',lang==='fr'?'EN':'FR','mini')+(view==='legacy'?go('more','Retour','Back','mini'):'');
 id('bc-main').innerHTML=content;
 id('bc-nav').innerHTML=nav.map(function(k){return btn('go',k[1],active===k[0]?'current':'',k[0]);}).join('');
 d.documentElement.setAttribute('data-bir-screen',view);
 if(view==='supply')quote();
 message(msg);lastView=view;
}
function goTo(dest){
 if((owner||mock)&&['desk','more','legacy'].indexOf(dest)<0)dest='desk';
 if(!manager&&/^(stock|report|network|supply)$/.test(dest))return;
 if(dest==='sale'&&role!=='POS'||dest==='buy'&&role==='DAE')return;
 if(view==='forum')saveDraft();
 if(dest!=='supply'&&dest!=='stock')selected='';
 view=dest;message('');render();w.scrollTo(0,0);
 if(view==='forum'&&!rooms[scope])request('bir_room',{scope:scope});
 if(view==='stock'&&!sims)request('bir_stock');
 if(view==='supply'&&(!policy||now()-policy.at>300000))request('commission_policy');
}
// Advanced controllers poll independently. Load them once and only when their screens are requested.
var modules=["control-tower-v2611.js", "control-tower-v270.js", "control-tower-v271.js", "balance-engine-v280.js", "control-tower-v280.js", "control-tower-v290.js", "control-tower-v290-ops.js", "field-recovery-v291.js", "pilotage-v292.js", "war-room-v294.js", "field-ops-v297.js"],moduleIndex=0,modulesLoading=false;
function loadTools(done){
 if(modulesLoading)return;
 modulesLoading=true;
 function next(){
   if(moduleIndex===modules.length){modulesLoading=false;done();return;}
   var tag=d.createElement('script');tag.src=modules[moduleIndex];tag.async=false;
   tag.onload=function(){moduleIndex++;next();};
   tag.onerror=function(){modulesLoading=false;message(tr('Outil indisponible. Réessayez.','Tool unavailable. Retry.'));};
   d.body.appendChild(tag);
 }
 next();
}
function old(key){
 if(moduleIndex<modules.length){message(tr('Ouverture des outils…','Opening tools…'));loadTools(function(){old(key);});return;}
 var parts=key.split('|'),el=id(parts[1]),p=el;
 legacy=parts[0];
 while(p&&p!==d.body){if(p.tagName==='DETAILS')p.open=true;if(p.getAttribute('data-tab-panel'))legacy=p.getAttribute('data-tab-panel');p=p.parentElement;}
 goTo('legacy');L.tab(legacy);
 if(el)w.setTimeout(function(){el.scrollIntoView();w.scrollBy(0,-72);},100);
}
function saveDraft(){if(!id('bc-post'))return;var text=val('bc-post');if(!draft[scope]||draft[scope].text!==text)draft[scope]={text:text,key:now()+'_'+Math.random().toString(36).slice(2)};}
function click(e){
 var b=e.target;
 while(b&&b!==d.body&&!b.getAttribute('data-do'))b=b.parentElement;
 if(!b||b===d.body||b.disabled)return;
 var action=b.getAttribute('data-do'),key=b.getAttribute('data-key'),a=rooms[scope],row;
 if(account(cfg())!==profile||mock!==!!B.isMockWorkspace()){w.location.reload();return;}
 if(action==='go')goTo(key);
 else if(action==='lang'){lang=lang==='fr'?'en':'fr';B.setUiLanguage(lang);render();}
 else if(action==='privacy'){privateView=!privateView;render();}
 else if(action==='legacy')old(key);
 else if(action==='device'&&/^(openAccounts|openManagement|verifySim|prepareRobotPermissions|openPinSettings|openBatteryOptimizationSettings|startRobot|stopRobot)$/.test(key)){
   if(key==='stopRobot'&&!w.confirm(tr('Arrêter le Robot ?','Stop the Robot?')))return;
   B[key]();w.setTimeout(resume,700);
 }
 else if(action==='proof'){receipt=key;goTo('proof');}
 else if(action==='filter'){search=val('bc-search');filter=key;render();}
 else if(action==='amount'){id('bc-amount').value=key;quote();}
 else if(action==='send')submit();
 else if(action==='rates')request('commission_policy');
 else if(action==='balance')L.execute('check-balance');
 else if(action==='history')L.execute('last-transactions');
 else if(action==='fund'&&direct(key)){selected=key;goTo('supply');}
 else if(action==='refresh'&&now()-lastRefresh>5000){lastRefresh=now();L.refresh();message(tr('Actualisation demandée.','Refresh requested.'));}
 else if(action==='audit'&&manager&&w.confirm(tr('Contrôler le réseau ? Blue pourra être interrogé pour les preuves manquantes.','Check network? Blue may be queried for missing evidence.'))){B.refreshDashboardLive();message(tr('Demande transmise. Consultez les heures des relevés.','Request sent. Check the timestamps.'));}
 else if(action==='check'&&manager&&(direct(key)||stockName(key))){id('balanceChildNode').value=key;L.execute('child-balance');}
 else if(action==='stock'&&manager)request('bir_stock');
 else if(action==='assign'&&manager){selected=key;render();if(id('bc-editor'))id('bc-editor').scrollIntoView();}
 else if(action==='save'&&manager&&sims){
   row=stockName(selected);var name=val('bc-name'),zone=val('bc-zone'),sim=val('bc-sim'),node=val('bc-code').toUpperCase();
   if(row){
     if(w.confirm(row.node_code+' · '+row.phone_number+' → '+(name||tr('Libre','Free'))+' ?'))request('bir_assign',{child:row.node_code,name:name,zone:zone,available:!name});
   }else if(!node||!/^\d{9}$/.test(sim))message(tr('Contrôlez l’identifiant et les 9 chiffres.','Check identifier and 9 digits.'));
   else if(w.confirm(tr('Répertorier sans appairage','Register without pairing')+' · '+node+' · '+sim+' ?'))request('shadow_enroll',{node_code:node,phone_number:sim,display_name:name,zone:zone,inventory_only:true});
 }
 else if(action==='room'){saveDraft();scope=key;render();request('bir_room',{scope:scope});}
 else if(action==='earlier'&&a&&a.posts.length){saveDraft();request('bir_room',{scope:scope,before:a.posts[0].id});}
 else if(action==='whatsapp'&&a&&a.link)B.openOfficialGroup(a.link);
 else if(action==='post'&&a){saveDraft();if(draft[scope].text&&w.confirm(tr('Publier dans ce groupe ?','Post to this group?')))request('bir_post',{scope:scope,key:draft[scope].key,message:draft[scope].text});}
 else if(action==='link'&&a&&a.moderator&&w.confirm(tr('Modifier le lien de cette équipe ?','Change the team link?')))request('bir_link',{scope:scope,url:val('bc-link')});
 else if(action==='hide'&&a&&a.moderator&&w.confirm(tr('Masquer ce message ?','Hide post?')))request('bir_moderate',{scope:scope,id:Number(key)});
 else if(action==='fetch'&&((mock&&key==='mercenary_list')||(owner&&/^(owner_snapshot|owner_distribution_command_center)$/.test(key))))request(key);
}
function changed(){
 if(!/^(home|report|track|proof|robot)$/.test(view)||d.hidden)return;
 w.clearTimeout(drawTimer);drawTimer=w.setTimeout(function(){
   if(/^(home|report|track|proof|robot)$/.test(view)&&!val('bc-search')&&d.activeElement!==id('bc-search'))render();
 },120);
}
function resume(){
 if(d.hidden)return;
 var c=cfg();if(account(c)!==profile||mock!==!!B.isMockWorkspace()){w.location.reload();return;}
 conf=c;changed();
}
function poll(){if(d.hidden)return false;var interval=data().commands.some(waiting)?10000:180000;if(now()-lastRead<interval)return false;lastRead=now();return true;}
function start(){
 if(!B||!api||!D||!L||!B.getConfiguration){loadTools(function(){});return;}
 try{
   conf=cfg();role=String(conf.role||'').toUpperCase();profile=account(conf);lang=B.getUiLanguage()==='en'?'en':'fr';
   mock=!!B.isMockWorkspace();supervisor=!!conf.super_admin_workspace;owner=!!conf.owner_admin_workspace||supervisor;
   manager=!mock&&!owner&&(role==='DAE'||role==='DSM');scope=role==='POS'?'parent':'team';
   if(mock||owner)view='desk';
   if(manager)try{policy=JSON.parse(localStorage.getItem(storage())||'null');}catch(ignore){}
   api.onCounterAction=response;
   var prev=api.onPlatformAction;api.onPlatformAction=function(a){if(a&&/^commission_/.test(a._action))cachePolicy(a);if(prev)prev(a);};
   var created=api.onCommandCreated;api.onCommandCreated=function(a){
      created(a);if(a&&!a.error&&a.command&&a.command.public_id&&view!=='legacy'&&!owner&&!mock){receipt=a.command.public_id;goTo('proof');}
   };
   d.body.insertAdjacentHTML('afterbegin','<div id="bc-top" class="bc"></div><div id="bc-message" class="bc" role="status" hidden></div><div id="bc-main" class="bc"></div><div id="bc-nav" class="bc"></div>');
   ['bc-top','bc-main','bc-nav'].forEach(function(k){id(k).addEventListener('click',click);});
   id('bc-main').addEventListener('input',function(e){
    if(e.target.id==='bc-amount')quote();
    if(e.target.id==='bc-post')saveDraft();
    if(e.target.id==='bc-simulate'){var q=D.quote(val('bc-simulate'),750);id('bc-simulated').textContent=q?tr('Commission ','Commission ')+f(q.commission)+tr(' · Débit virtuel ',' · Virtual debit ')+f(q.base-q.commission):'—';}
   });
   id('bc-main').addEventListener('change',function(e){if(e.target.id==='bc-child'){selected=e.target.value;quote();}});
   d.addEventListener('visibilitychange',resume);
   w.addEventListener('focus',resume);
   lastRead=now();render();
 }catch(err){d.documentElement.removeAttribute('data-bir-screen');loadTools(function(){});if(w.console)console.error('BIR counter initialization failed',err.name);}
}
w.BirStore={changed:changed,rate:rate,allowRetail:allowRetail,matchesChild:matchesChild,poll:poll};
if(d.readyState==='loading')d.addEventListener('DOMContentLoaded',start);else start();
}(window,document));
