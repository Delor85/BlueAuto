import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {readFileSync} from 'node:fs';
import {commerce} from '../src/commerce.mjs';
const db=new DatabaseSync(':memory:');
db.exec("CREATE TABLE nodes(node_code TEXT PRIMARY KEY,parent_node_code TEXT,role TEXT,phone_number TEXT,active INTEGER DEFAULT 1); CREATE TABLE devices(node_code TEXT,active INTEGER); CREATE TABLE shadow_accounts(node_code TEXT,created_by_node_code TEXT,display_name TEXT,zone TEXT,terminal_type TEXT);");
const sql=readFileSync(new URL('../migrations/0012_bir_commerce.sql',import.meta.url),'utf8');
db.exec(sql);db.exec(sql);
const people={};
for(const [node_code,role,parent_node_code] of [['A','DAE',null],['B','DSM','A'],['C','POS','B'],['D','DSM','A'],['E','POS','D']]){
 people[node_code]={node_code,role,parent_node_code};
 db.prepare('INSERT INTO nodes(node_code,role,parent_node_code) VALUES(?,?,?)').run(node_code,role,parent_node_code);
}
const d1={prepare(q){const s=db.prepare(q);return {bind(...args){return {
 first:()=>s.get(...args),all:()=>({results:s.all(...args)}),run:()=>({meta:s.run(...args)})
};}};}};
const call=(who,action,obj={})=>commerce(d1,people[who],'bir_'+action,obj,Error);
const post={scope:'team',key:'example_request_001',message:'Réunion demain'};
await call('B','post',post);await call('B','post',post);
assert.equal((await call('C','room',{scope:'parent'})).posts.length,1);
assert.equal((await call('D','room',{scope:'team'})).posts.length,0);
assert.equal((await call('B','room',{scope:'parent'})).posts.length,0);
await assert.rejects(call('C','moderate',{scope:'parent',id:1}),/ROOM_FORBIDDEN/);
await assert.rejects(call('C','room',{scope:'team'}),/ROOM_FORBIDDEN/);
await assert.rejects(call('B','post',{...post,message:'PIN 0000'}),/INVALID_INPUT/);
await assert.rejects(call('B','post',{...post,message:'different'}),/INVALID_INPUT/);
await assert.rejects(call('B','link',{scope:'team',url:'https://chat.whatsapp.com.example.org/link'}),/INVALID_INPUT/);
await call('B','link',{scope:'team',url:'https://chat.whatsapp.com/abcdefghijklmnop'});
assert.ok((await call('C','room',{scope:'parent'})).link);
await call('B','moderate',{scope:'team',id:1});
assert.equal((await call('C','room',{scope:'parent'})).posts.length,0);
assert.equal((await call('B','stock')).stock[0].paired,0);
await assert.rejects(call('C','stock'),/ROOM_FORBIDDEN/);
await assert.rejects(call('B','assign',{child:'E',name:'Autre'}),/ROOM_FORBIDDEN/);
assert.equal((await call('B','assign',{child:'C',name:'Boutique'})).stock[0].assignee,'Boutique');
assert.equal((await call('B','assign',{child:'C',available:true})).stock[0].assignee,'');
db.close();
console.log('BIR D1 contracts passed');
