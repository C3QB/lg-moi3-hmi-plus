#!/usr/bin/env python3
"""Build independent receiver experiments; never deploy or modify the input dump."""
import argparse, hashlib, json, os, subprocess, sys
from pathlib import Path
p=argparse.ArgumentParser(description=__doc__)
p.add_argument('--zig',required=True,type=Path)
p.add_argument('--library',required=True,type=Path)
p.add_argument('--out',required=True,type=Path)
p.add_argument('--nav-compat',action='store_true',help='Accept-and-ignore only newer 0x8006/0x8007 navigation notifications on native navigation endpoints')
p.add_argument('--worker',action='store_true',help='Event-driven private transport worker; requires --reliable --live')
p.add_argument('--reliable',action='store_true',help='Bounded ACK/retry window; requires matched helper')
p.add_argument('--live',action='store_true',help='Also send secondary records over bounded nonblocking Unix datagrams')
p.add_argument('--map-only',action='store_true',help='Advertise secondary native turn-card capability (requires separate GAL4.3 request experiment)')
p.add_argument('--aux-map',action='store_true',help='Experimental AUXILIARY navigation provider; logical display1 and physical output unchanged')
p.add_argument('--external-config',action='store_true',help='Read verified cluster controls from /tmp/moi3-aa-cluster/cluster.ini at discovery')
p.add_argument('--nav-translate',action='store_true',help='Experimental bounded modern navigation adapter through verified stock callbacks')
p.add_argument('--pinch-test',action='store_true',help='Explicit cluster-only synthetic pinch experiment')
p.add_argument('--startup-focus',action='store_true',help='Bounded retry of secondary video focus during initial setup')
p.add_argument('--session-recovery',action='store_true',help='Recover lost decoder history using secondary focus and a fresh decoding prefix')
p.add_argument('--session-end',action='store_true',help='Explicitly retire secondary video on native router or channel shutdown')
p.add_argument('--session-liveness',action='store_true',help='Bound stale sessions using native shutdown preparation and incoming GAL activity')
p.add_argument('--quality-profile',action='store_true',help='Read a startup-frozen local output-FPS profile at 720p')
a=p.parse_args()
if a.worker and not (a.reliable and a.live):p.error('--worker requires --reliable --live')
if a.session_recovery and not (a.startup_focus and a.worker and a.reliable and a.live and a.external_config):
 p.error('--session-recovery requires --startup-focus --worker --reliable --live --external-config')
if a.session_end and not a.session_recovery:p.error('--session-end requires --session-recovery')
if a.session_liveness and not a.session_end:p.error('--session-liveness requires --session-end')
if a.quality_profile and (not (a.session_recovery and a.map_only) or a.pinch_test or a.aux_map):
 p.error('--quality-profile requires --session-recovery --map-only and the standard cluster input')
stock=a.library.read_bytes()
here=Path(__file__).resolve().parent
inject=here.parent/'aacluster'/'inject'/'inject.py'
sys.path.insert(0,str(inject.parent))
from receiver_abi import REBASED, stage_receiver_source, stock_abi
abi=stock_abi(stock)
if abi is None:p.error('Unknown stock library')
a.out=a.out.resolve();a.out.mkdir(parents=True,exist_ok=True)
source=stage_receiver_source(here,a.out/'source',abi) if abi in REBASED else here/'receiver.c'
env=os.environ.copy();env.update(ZIG_LIB_DIR=str(a.zig.parent/'lib'),ZIG_GLOBAL_CACHE_DIR=str(a.out/'zig-global'),ZIG_LOCAL_CACHE_DIR=str(a.out/'zig-local'))
def run(args):
 r=subprocess.run([str(v) for v in args],env=env,capture_output=True,text=True)
 if r.returncode:raise SystemExit(r.stdout+r.stderr)
flags=['cc','-target','aarch64-linux-gnu','-c','-Os','-ffreestanding','-fno-stack-protector','-fno-plt','-fPIC','-fno-asynchronous-unwind-tables','-fno-unwind-tables','-fomit-frame-pointer','-mgeneral-regs-only','-mno-outline-atomics','-Wall','-Wextra','-Werror']
variants=[]
for profile,value in [('observe',0),('primary',1),('cluster',2)]:
 stem=a.out/profile
 profile_flags=[flag for flag in flags if not (flag=='-fno-plt' and a.quality_profile and profile=='cluster')]
 if abi in REBASED:profile_flags.extend(['-I',str(here)])
 if a.session_end and profile=='cluster':profile_flags.append('-DCLUSTER_SESSION_END=1')
 if a.session_liveness and profile=='cluster':profile_flags.append('-DCLUSTER_SESSION_LIVENESS=1')
 features=(
  (a.nav_compat or a.nav_translate,'DIAG_IGNORE_NAV_EXTENSIONS'),
  (a.nav_translate,'DIAG_TRANSLATE_NAV_EXTENSIONS'),
  (a.live,'CLUSTER_LIVE=1'),
  (a.reliable,'CLUSTER_RELIABLE=1'),
  (a.worker,'CLUSTER_RELIABLE_WORKER=1'),
  (a.map_only,'CLUSTER_MAP_ONLY=1'),
  (a.aux_map,'CLUSTER_AUX_MAP=1'),
  (a.external_config,'CLUSTER_EXTERNAL_CONFIG=1'),
  (a.pinch_test,'CLUSTER_PINCH_TEST=1'),
  (a.startup_focus and profile=='cluster','CLUSTER_STARTUP_FOCUS=1'),
  (a.session_recovery and profile=='cluster','CLUSTER_SESSION_RECOVERY=1'),
  (a.quality_profile and profile=='cluster','CLUSTER_QUALITY_PROFILE=1'),
 )
 profile_flags.extend('-D'+flag for enabled,flag in features if enabled)
 run([a.zig,*profile_flags,f'-DCLUSTER_PROFILE={value}','-o',stem.with_suffix('.o'),source])
 run([a.zig,'ld.lld','-T',here/'receiver.ld','-o',stem.with_suffix('.elf'),stem.with_suffix('.o')])
 run([a.zig,'objcopy','-O','binary',stem.with_suffix('.elf'),stem.with_suffix('.bin')])
 for minor in [5,7]:
  output=a.out/f'{profile}-1{minor}.so'
  run([sys.executable,inject,a.library,stem.with_suffix('.bin'),output,'--no-suppress',*(['--aap17'] if minor==7 else [])])
  data=output.read_bytes();variants.append(dict(name=output.name,profile=profile,minor=minor,sha256=hashlib.sha256(data).hexdigest()))
manifest=dict(transport_source_sha256=hashlib.sha256((here/'cluster_reliable.h').read_bytes()).hexdigest(),worker=a.worker,reliable=a.reliable,pinch_test=a.pinch_test,nav_translate=a.nav_translate,external_config=a.external_config,nav_compat=(a.nav_compat or a.nav_translate),live=a.live,map_only=a.map_only,aux_map=a.aux_map,stock_md5=hashlib.md5(stock).hexdigest(),receiver_sha256=hashlib.sha256((here/'receiver.c').read_bytes()).hexdigest(),observer_sha256=hashlib.sha256((here.parent/'aacluster'/'diagnostics'/'protocol_trace.c').read_bytes()).hexdigest(),variants=variants)
manifest['nav_snapshot']=a.nav_translate
if abi in REBASED:manifest['stock_abi']=abi
manifest['startup_focus']=a.startup_focus
if a.startup_focus:
 manifest['startup_focus_source_sha256']=hashlib.sha256((here/'cluster_start_focus.h').read_bytes()).hexdigest()
manifest['session_recovery']=a.session_recovery
manifest['session_end']=a.session_end
manifest['session_liveness']=a.session_liveness
if a.session_recovery:
 manifest['session_recovery_source_sha256']=hashlib.sha256((here/'cluster_session_recovery.h').read_bytes()).hexdigest()
manifest['quality_profile']=a.quality_profile
if a.quality_profile:
 manifest['quality_profile_source_sha256']=hashlib.sha256((here/'cluster_quality.h').read_bytes()).hexdigest()
(a.out/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
print(json.dumps(manifest,indent=2))
