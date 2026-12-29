"""Exercise the sync script against disconnected local Git fixtures. No pushes to GitHub."""
from pathlib import Path
import subprocess
import shutil
import tempfile
import os

root = Path(__file__).resolve().parents[2]
def git(repo,*args):
    return subprocess.check_output(['git',*args], cwd=repo, text=True, stderr=subprocess.STDOUT).strip()

def commit(repo, message):
    git(repo,'add','.')
    git(repo,'-c','user.name=Test','-c','user.email=test@example.invalid','commit','-qm',message)

def check(mode):
    with tempfile.TemporaryDirectory(dir=root / 'cinema/build') as tmp:
        path = Path(tmp)
        upstream = path/'upstream'
        fork = path/'fork'
        git(path,'init','-q','-b','main',str(upstream))
        (upstream/'README.md').write_text('Upstream\n')
        (upstream/'player').write_text('base\n')
        commit(upstream,'base')
        git(path,'clone','-q',str(upstream),str(fork))
        git(fork,'config',f'url.{upstream}.insteadOf','https://github.com/yashoncode/meetube.git')
        (fork/'README.md').write_text('Fork\n')
        (fork/'player').write_text('custom\n')
        for name in ['settings.gradle','build.gradle','cinema/ott/prepare.py',
                'cinema/ott/app/src/main/AndroidManifest.xml',
                'cinema/aether/prepare.py','cinema/aether/LightingPane.kt','cinema/aether/PlaybackHost.inc',
                'mobile/src/stmobile/java/com/newtube/mobile/ui/meetune/MeeTuneSettings.java',
                'mobile/src/stmobile/java/com/newtube/mobile/ui/meetune/MeeTuneActivity.java',
                'cinema/ott/host/com/newtube/mobile/ott/EmbeddedOtt.java',
                'cinema/ott/host/com/newtube/mobile/ott/OttStyleProvider.java',
                'mobile/src/stmobile/java/com/newtube/mobile/MobileMainApplication.java',
                'cinema/tools/check.py','cinema/tools/sync.sh','cinema/cinema.gradle',
                'mobile/build.gradle','mobile/src/stmobile/AndroidManifest.xml','cinema/src/main/res/values/cinema.xml',
                *['mobile/src/stmobile/java/com/newtube/mobile/'+p+'.java' for p in [
                    'ui/playback/MobilePlaybackActivity','ui/playback/MeeTunePlayerSkin',
                    'ui/hable/HablePanel','ui/hable/JoyrideAccess','ui/hable/Hable','ui/hable/HableService','ui/hable/HomeLens','ui/hable/UniverseRenderer','ui/hable/UniverseMotion','ui/vision/Vision',
                    'player/HomePreviewPlayer','player/ShortsPeekPlayer','ui/browse/MobileBrowseActivity',
                    'ui/meetune/JoiArtwork','ui/meetune/JoiStripLoop', 'ui/meetune/MeeTuneActivity', 'ui/meetune/JoiDock','ui/meetune/JoiPortrait','ui/browse/GreetingOverlay','ui/common/Haptics','ui/settings/SettingsPages','update/AppUpdates']]]:
            (fork/name).parent.mkdir(parents=True,exist_ok=True)
            shutil.copy2(root/name, fork/name)
        directory = 'cinema/src/main/java/com/newtube/mobile/ott'
        shutil.copytree(root/directory,fork/directory)
        commit(fork,'Cinema')
        start=git(fork,'rev-parse','main')
        if mode != 'unchanged':
            (upstream/'README.md').write_text('New upstream\n')
            (upstream/'addition').write_text('New feature\n')
            if mode == 'conflict':
                (upstream/'player').write_text('incompatible\n')
            if mode == 'aether':
                path = upstream/'mobile/src/stmobile/java/com/newtube/mobile/ui/meetune/AetherHost.java'
                path.parent.mkdir(parents=True)
                path.write_text('unexpected')
            if mode == 'embedded':
                path = upstream/'cinema/ott/app/src/main/AndroidManifest.xml'
                path.parent.mkdir(parents=True)
                path.write_text('<unexpected/>')
            if mode == 'ott':
                path = upstream/'cinema/src/main/java/com/newtube/mobile/ott/Unreviewed.java'
                path.parent.mkdir(parents=True)
                path.write_text('unexpected')
            if mode in ('vision','prism'):
                name = 'vision/Renderer' if mode=='vision' else 'common/Prism'
                path = upstream/('mobile/src/stmobile/java/com/newtube/mobile/ui/'+name+'.java')
                path.parent.mkdir(parents=True)
                path.write_text('unexpected')
            if mode in ('universe','backup'):
                path = upstream / ('meetube-windows/src/components/layout/universeGL.ts' if mode=='universe'
                                   else 'mobile/src/main/res/xml/data_extraction_rules.xml')
                path.parent.mkdir(parents=True)
                path.write_text('unreviewed')
            if mode in ('glass','joyride'):
                path = upstream/('mobile/src/stmobile/java/com/newtube/mobile/ui/designsystem/GlassTheme.java'
                                 if mode=='glass' else 'cinema/joyride/app/src/main/AndroidManifest.xml')
                path.parent.mkdir(parents=True,exist_ok=True)
                path.write_text('unreviewed')
            if mode == 'hable':
                path = upstream/'mobile/src/stmobile/java/com/newtube/mobile/ui/hable/Remote.java'
                path.parent.mkdir(parents=True)
                path.write_text('unexpected')
            if mode == 'joi':
                path = upstream/'mobile/src/stmobile/java/com/newtube/mobile/ui/meetune/JoiOverride.java'
                path.parent.mkdir(parents=True)
                path.write_text('unexpected')
            if mode == 'protected':
                (upstream/'cinema').mkdir()
                (upstream/'cinema/override').write_text('unsafe\n')
            commit(upstream,'update')
        result = subprocess.run(['bash','cinema/tools/sync.sh'],cwd=fork,env={**os.environ,
                'GIT_ALLOW_PROTOCOL':'file','GITHUB_OUTPUT':''},capture_output=True,text=True)
        assert git(fork,'rev-parse','main') == start
        assert git(fork,'show','main:player') == 'custom'
        assert (fork/'README.md').read_text() == 'Fork\n'
        assert (result.returncode == 0) == (mode in ['merge','unchanged']), result
        if mode == 'merge':
            assert git(fork,'show','HEAD:addition') == 'New feature'
            assert git(fork,'show','HEAD:player') == 'custom'
            assert git(fork,'rev-parse','HEAD^2') == git(upstream,'rev-parse','HEAD')
        print('sync:',mode,'passed')
(root/'cinema/build').mkdir(exist_ok=True)
for case in ('unchanged','merge','conflict','protected','ott','embedded','joi','aether','hable','vision','prism','universe','backup','glass','joyride'):
    check(case)
