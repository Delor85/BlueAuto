const assert=require('node:assert/strict');
const D=require('../main/assets/bir-domain.js');
for(const [bps,commission,total] of [[0,0,5000],[800,400,5400],[900,450,5450],[1000,500,5500]]){
 assert.deepEqual(D.quote('5000',bps),{base:5000,bps,commission,total});
}
for(const amount of ['0','1.5','5e3','-20','0999','999999999'])assert.equal(D.quote(amount,900),null);
assert.equal(D.quote(5000,null),null);
assert.equal(D.quote(300000000,900).commission,27000000);
const now=Date.now(),root={node_code:'A',official_node_code:'OU1',role:'DAE'};
const direct={node_code:'B',parent_node_code:'OU1',role:'DSM',balance:0,balance_reusable:true,balance_quality:'EXACT',observed_at:now-500};
const pos={...direct,node_code:'C',parent_node_code:'B',role:'POS',balance:5500};
const rows=D.network(root,[direct,direct,pos,{...pos,node_code:'D',parent_node_code:'E'},{...pos,node_code:'F',observed_at:now-4000000}],now);
assert.deepEqual(D.summary(rows),{total:5500,recent:2,unknown:1});
assert.equal(rows.filter(x=>x.direct).length,1);
assert.equal(D.network(pos,[direct],now).length,0);
assert.equal(D.facts({...pos,balance:null},now).amount,null);
const order={executor_node_code:'A',amount:300,target_phone:'622222222',completed_at:new Date(now-40000).toISOString()};
for(const state of ['PENDING','UNKNOWN','LEASED','PIN_SUBMITTED'])assert.equal(D.risk([{...order,state}],root,order.target_phone,300,now),'blocked');
assert.equal(D.risk([{...order,state:'SUCCEEDED'}],root,order.target_phone,300,now),'repeat');
assert.equal(D.risk([{...order,state:'UNKNOWN'}],root,order.target_phone,400,now),'');
const settled={SUCCEEDED:true,UNKNOWN:true};
const backlog=Array.from({length:82},(_,i)=>({public_id:'v'+i,state:'SUCCEEDED',updated_at:new Date(now-i*1000).toISOString()}));
const queue=D.merge([{public_id:'v0',state:'SUCCEEDED',amount:455}],[{public_id:'wait',state:'PENDING'},...backlog,{public_id:'v0',state:'PENDING'}],settled);
assert.equal(queue.length,80);
assert.equal(queue[0].public_id,'wait');
assert.equal(queue[1].public_id,'v0');
assert.equal(queue[1].state,'SUCCEEDED');
assert.equal(queue[1].amount,455);
console.log('BIR client contracts passed');
