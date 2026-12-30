/* Only the existing Worker authentication can supply auth. No USSD or ledger writes. */
export async function commerce(db, auth, action, input, ApiError) {
  const deny = () => { throw new ApiError('ROOM_FORBIDDEN','Périmètre commercial non autorisé.',403); };
  const bad = () => { throw new ApiError('INVALID_INPUT','Vérifiez le contenu de la demande.',422); };
  const text = v => typeof v === 'string' ? v.trim().replace(/[\x00-\x1f\x7f]/g,' ') : '';
  const self=auth.node_code, manager=['DAE','DSM'].includes(auth.role);
  const parent=auth.parent_node_code;
  if (!self || (!manager && auth.role !== 'POS')) deny();
  if (action === 'bir_stock' || action === 'bir_assign') {
    if (!manager) deny();
    const childRole=auth.role==='DAE'?'DSM':'POS';
    if (action === 'bir_assign') {
      const child=text(input.child).toUpperCase(), name=text(input.name), zone=text(input.zone);
      if (!child || name.length>90 || zone.length>80 || (!name && input.available!==true)) bad();
      const saved=await db.prepare(
        'INSERT INTO bir_allocations(node_code,manager,assignee,zone) '+
        'SELECT node_code,parent_node_code,?,? FROM nodes WHERE node_code=? AND parent_node_code=? AND role=? AND active=1 '+
        'ON CONFLICT(node_code) DO UPDATE SET manager=excluded.manager,assignee=excluded.assignee,zone=excluded.zone,'+
        "changed_at=strftime('%Y-%m-%dT%H:%M:%fZ','now')"
      ).bind(name,zone,child,self,childRole).run();
      if (!saved.meta.changes) deny();
    }
    const stock=await db.prepare(
      "SELECT n.node_code,n.phone_number,n.role,COALESCE(a.assignee,s.display_name,'') AS assignee,"+
      "COALESCE(a.zone,s.zone,'') AS zone,s.terminal_type,"+
      "EXISTS(SELECT 1 FROM devices d WHERE d.active=1 AND d.node_code=n.node_code) AS paired "+
      "FROM nodes n LEFT JOIN bir_allocations a ON a.node_code=n.node_code AND a.manager=n.parent_node_code "+
      "LEFT JOIN shadow_accounts s ON s.node_code=n.node_code AND s.created_by_node_code=n.parent_node_code "+
      "WHERE n.parent_node_code=? AND n.role=? AND n.active=1 ORDER BY n.node_code"
    ).bind(self,childRole).all();
    return {stock:stock.results||[]};
  }
  const up=input.scope==='parent';
  if (up ? !parent || auth.role==='DAE' : !manager || input.scope!=='team') deny();
  const room=up?parent:self;
  const membership=await db.prepare(
    'SELECT node_code FROM nodes WHERE node_code=? AND active=1 AND role=?'
  ).bind(room,up?(auth.role==='DSM'?'DAE':'DSM'):auth.role).first();
  if(!membership)deny();
  if(action==='bir_post'){
    const message=text(input.message),key=text(input.key);
    if (!message || message.length>700 || !/^[a-z0-9_-]{12,86}$/i.test(key) ||
        /\b(?:pin|mot de passe|password)\s*[:=]?\s*\d/i.test(message) || /\*\d+[*#]/.test(message)) bad();
    const last=await db.prepare(
      "SELECT COUNT(*) AS n FROM bir_posts WHERE author=? AND posted_at>strftime('%Y-%m-%dT%H:%M:%fZ','now','-60 seconds')"
    ).bind(self).first();
    if(last.n>=15)throw new ApiError('RATE_LIMIT','Patientez avant de publier.',429);
    await db.prepare('INSERT INTO bir_posts(room,author,request_key,message) VALUES(?,?,?,?) ON CONFLICT(author,request_key) DO NOTHING')
      .bind(room,self,key,message).run();
    const post=await db.prepare('SELECT room,message FROM bir_posts WHERE author=? AND request_key=?').bind(self,key).first();
    if(!post||post.room!==room||post.message!==message)bad();
  }else if(action==='bir_moderate'){
    if(up)deny();
    if(!Number.isSafeInteger(input.id)||input.id<=0)bad();
    await db.prepare('UPDATE bir_posts SET hidden_by=? WHERE room=? AND id=? AND hidden_by IS NULL')
      .bind(self,room,input.id).run();
  }else if(action==='bir_link'){
    if(up)deny();
    const url=text(input.url);
    if(url&&!/^https:\/\/chat\.whatsapp\.com\/[a-zA-Z0-9_-]{16,40}$/.test(url))bad();
    await db.prepare('INSERT INTO bir_rooms(parent,link) VALUES(?,?) ON CONFLICT(parent) DO UPDATE SET link=excluded.link')
      .bind(room,url).run();
  }else if(action!=='bir_room')bad();
  const before=Number(input.before)||Number.MAX_SAFE_INTEGER;
  if(!Number.isSafeInteger(before)||before<1)bad();
  const posts=await db.prepare('SELECT id,author,message,posted_at FROM bir_posts WHERE room=? AND hidden_by IS NULL AND id<? ORDER BY id DESC LIMIT 31')
    .bind(room,before).all();
  const link=(await db.prepare('SELECT link FROM bir_rooms WHERE parent=?').bind(room).first())?.link||'';
  const list=posts.results||[];
  return {room,scope:input.scope,moderator:!up,link,earlier:list.length>30,posts:list.slice(0,30).reverse()};
}
