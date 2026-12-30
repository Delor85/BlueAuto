/* Domain functions shared by the Android 6 WebView and contract tests. No side effects. */
(function(root,factory){
    if(typeof module==='object'&&module.exports)module.exports=factory();
    else root.BirDomain=factory();
}(this,function(){
    'use strict';
    function code(x){return String(x||'').trim().toUpperCase();}
    function integer(x){return /^(0|[1-9]\d*)$/.test(String(x));}
    function quote(base,bps){
        if(!integer(base)||!integer(bps)||Number(base)<1||Number(base)>999999999||Number(bps)>5000)return null;
        var commission=Math.floor(Number(base)*Number(bps)/10000);
        if(Number(base)+commission>999999999)return null;
        return {base:Number(base),bps:Number(bps),commission:commission,total:Number(base)+commission};
    }
    function facts(node,now){
        node=node||{};
        var raw=node.balance, value=(raw!==null&&raw!==undefined&&String(raw).trim()!==''&&isFinite(Number(raw))&&Number(raw)>=0)?Number(raw):null;
        var time=node.balance_evidence_at||node.operator_event_at||node.balance_observed_at||node.balance_at||node.observed_at||'';
        var stamp=typeof time==='number'?time:Date.parse(time),age=now-stamp;
        var exact=code(node.balance_quality||node.evidence_quality)==='EXACT'&&node.balance_reusable===true;
        var state=value===null?'missing':!exact?'estimate':!isFinite(age)||age<0||age>3600000?'old':'recent';
        return {amount:value,state:state,time:time,source:node.evidence_kind||node.balance_source||node.source||'',low:state==='recent'&&Number(node.low_stock_threshold||node.stock_threshold||0)>value};
    }
    function same(node,key){
        var k=code(key);
        return !!k&&(code(node.node_code)===k||code(node.official_node_code)===k);
    }
    function network(c,nodes,now){
        var direct=[],tree=[],seen=Object.create(null),role=code(c.role),level=role==='DAE'?'DSM':role==='DSM'?'POS':'';
        function add(x,kind){
            var k=code(x.node_code||x.official_node_code);
            if(!k||seen[k]||same(c,k))return;
            seen[k]=true;
            var item={node:x,key:k,direct:kind,fact:facts(x,now)};
            tree.push(item);if(kind)direct.push(item);
        }
        if(level)nodes.forEach(function(n){
            if(code(n.role)===level&&same(c,n.parent_node_code||n.official_parent_node_code))add(n,true);
        });
        if(role==='DAE')nodes.forEach(function(n){
            if(code(n.role)==='POS'&&direct.some(function(parent){return same(parent.node,n.parent_node_code||n.official_parent_node_code);}))add(n,false);
        });
        return tree;
    }
    function summary(items){
        var out={total:0,recent:0,unknown:0};
        items.forEach(function(r){
            if(r.fact.state==='recent'){out.recent++;out.total+=r.fact.amount;}else out.unknown++;
        });
        return out;
    }
    function risk(history,node,phone,amount,now){
        var warning='';
        history.some(function(q){
            if(Number(q.amount)!==Number(amount)||!same(node,q.executor_node_code)||String(q.target_phone)!==String(phone))return false;
            var state=code(q.state||q.local_state);
            if(state==='UNKNOWN'||/^(PENDING|LEASED|DIALING|AWAITING_PIN|PIN_SUBMITTED|AWAITING_RESULT)$/.test(state)){warning='blocked';return true;}
            var elapsed=now-Date.parse(q.completed_at||q.updated_at||q.created_at);
            if(state==='SUCCEEDED'&&elapsed>=0&&elapsed<120000)warning='repeat';
            return false;
        });
        return warning;
    }
    function advice(rows,quantity){
        var confirmed=rows.filter(function(n){return n.state==='SUCCEEDED'&&Number(n.amount)>0;});
        if(confirmed.length<5||quantity===null)return null;
        var duration=Number(new Date(confirmed[0].completed_at))-Number(new Date(confirmed[confirmed.length-1].completed_at));
        if(!isFinite(duration)||duration<3600000)return null;
        var hourly=confirmed.slice(0,-1).reduce(function(sum,n){return sum+Number(n.amount);},0)*3600000/duration;
        return Math.floor(quantity/hourly*10)/10;
    }
    function merge(local,incoming,terminal){
        var seen=Object.create(null),items=[];
        local.concat(incoming).forEach(function(q){
            if(!q||!q.public_id)return;
            var old=seen[q.public_id];
            if(!old){old={};seen[q.public_id]=old;items.push(old);}
            if(terminal[old.state]&&!terminal[q.state])return;
            if(Date.parse(old.updated_at)>Date.parse(q.updated_at))return;
            Object.keys(q).forEach(function(k){if(k!=='__proto__')old[k]=q[k];});
        });
        function group(q){return !terminal[q.state]?0:q.state==='UNKNOWN'?1:2;}
        function stamp(q){return Date.parse(q.updated_at||q.created_at)||0;}
        items.sort(function(a,b){return group(a)-group(b)||stamp(b)-stamp(a);});
        return items.slice(0,Math.max(80,items.filter(function(q){return group(q)<2;}).length));
    }
    return {merge:merge,quote:quote,facts:facts,same:same,network:network,summary:summary,risk:risk,advice:advice};
}));
