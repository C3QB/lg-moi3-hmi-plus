#!/usr/bin/env python3
"""Execute the warm-start repair with ARM64 emulation at multiple ASLR bases."""
import argparse, hashlib, json, struct, sys
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--deps',required=True);p.add_argument('--stock',required=True,type=Path);a=p.parse_args();sys.path.insert(0,a.deps)
import patch_navigation_startup as patch
from unicorn import Uc,UC_ARCH_ARM64,UC_MODE_ARM,UC_HOOK_CODE
from unicorn.arm64_const import *
from capstone import Cs,CS_ARCH_ARM64,CS_MODE_ARM
stock=a.stock.read_bytes()
digest=hashlib.sha256(stock).hexdigest()
layout=patch.STARTUP_LAYOUTS.get(digest,patch.DEFAULT_LAYOUT)
output=patch.patch(stock);blob=patch.payload(layout)
if digest==patch.STOCK_1899_SHA:
 readiness=(0x54098,0x540b4)
 cold_start=(0x54148,0x542a0)
elif digest in (patch.STOCK_0870_SHA,patch.STOCK_0888_SHA,patch.STOCK_0889_SHA):
 readiness=(0x54050,0x54074)
 cold_start=(0x54084,0x54204)
else:
 readiness=(0x540d0,0x540f4)
 cold_start=(0x54104,0x54190)
assert stock[slice(*readiness)]==output[slice(*readiness)], 'readiness gate changed'
assert stock[slice(*cold_start)]==output[slice(*cold_start)], 'cold-start path changed'
# Every byte changed must belong to the redirected call, payload, or RX size fields.
phoff=struct.unpack_from('<Q',stock,32)[0];phsize,phcount=struct.unpack_from('<HH',stock,54)
allowed=set(range(layout.site,layout.site+4))|set(range(patch.CAVE,patch.CAVE+len(blob)))
for n in range(phcount):
 o=phoff+n*phsize
 if struct.unpack_from('<IIQ',stock,o)==(1,5,0):allowed.update(range(o+32,o+48))
assert all(i in allowed for i,(x,y) in enumerate(zip(stock,output)) if x!=y)
cases=[]
for base in (0,0x5579e87000):
 for existing in (False,True):
  u=Uc(UC_ARCH_ARM64,UC_MODE_ARM);u.mem_map(base,0x140000);u.mem_write(base,output[:0x122310+len(blob)])
  stack=0x7000000000;heap=stack+0x10000;stop=stack+0x20000
  u.mem_map(stack,0x30000);sp=stack+0x8000;obj=heap+0x1000
  u.reg_write(UC_ARM64_REG_SP,sp);u.reg_write(UC_ARM64_REG_LR,stop)
  saved={r:0x123000+r for r in range(UC_ARM64_REG_X19,UC_ARM64_REG_X29+1)}
  for r,v in saved.items():u.reg_write(r,v)
  u.reg_write(UC_ARM64_REG_X0,0xABC)
  u.mem_write(base+layout.singleton,struct.pack('<Q',obj if existing else 0))
  calls=[]
  def stub(uc,address,size,user):
   target=address-base
   if target not in (layout.alive,layout.allocator,layout.constructor,layout.init):return
   arg=uc.reg_read(UC_ARM64_REG_X0);calls.append((target,arg))
   if target==layout.alive:assert arg==0xABC
   elif target==layout.allocator:assert arg==0x10C8
   else:assert arg==obj
   # ABI permits all caller-saved registers to be clobbered.
   for r in range(UC_ARM64_REG_X0,UC_ARM64_REG_X18+1):uc.reg_write(r,0xBAD)
   uc.reg_write(UC_ARM64_REG_X0,obj if target==layout.allocator else 0)
   uc.reg_write(UC_ARM64_REG_PC,uc.reg_read(UC_ARM64_REG_LR))
  u.hook_add(UC_HOOK_CODE,stub)
  # Start at the replacement call, then stop at the original next instruction.
  u.reg_write(UC_ARM64_REG_PC,base+layout.site)
  u.emu_start(base+layout.site,base+layout.site+4,count=500)
  expected=[layout.alive]+([] if existing else [layout.allocator,layout.constructor])+[layout.init]
  assert [c[0] for c in calls]==expected,calls
  assert struct.unpack('<Q',u.mem_read(base+layout.singleton,8))[0]==obj
  assert u.reg_read(UC_ARM64_REG_SP)==sp
  for r,v in saved.items():assert u.reg_read(r)==v,(r,hex(u.reg_read(r)),hex(v))
  cases.append({'base':hex(base),'existing_singleton':existing,'calls':[hex(x) for x in expected],'passed':True})
try:patch.patch(output)
except ValueError:pass
else:raise AssertionError('Already patched executable accepted')
print(json.dumps({'sha256':hashlib.sha256(output).hexdigest(),'cases':cases,'changed_bytes_bounded':True,'readiness_and_cold_start_unchanged':True,'unknown_input_rejected':True},indent=2))
for i in Cs(CS_ARCH_ARM64,CS_MODE_ARM).disasm(blob,patch.CAVE):print(hex(i.address),i.mnemonic,i.op_str)
