"""Exercise actual version generation and release publication without public writes."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'scripts'))
import build_version
import publish_patch


class PatchDeliveryTest(unittest.TestCase):
    def test_every_commit_advances_a_numeric_patch_and_shallow_history_is_rejected(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            subprocess.run(['git', 'init', '-q', str(root)], check=True)
            subprocess.run(['git', '-C', str(root), 'config', 'user.email', 'test@example.invalid'], check=True)
            subprocess.run(['git', '-C', str(root), 'config', 'user.name', 'Test'], check=True)
            metadata = root / 'src/main/resources/fabric.mod.json'
            metadata.parent.mkdir(parents=True)
            metadata.write_text(json.dumps({'version': '1.1.0'}))
            subprocess.run(['git', '-C', str(root), 'add', '.'], check=True)
            subprocess.run(['git', '-C', str(root), 'commit', '-qm', 'First'], check=True)
            with patch.object(build_version, 'ROOT', root):
                self.assertEqual(build_version.build_version(), '1.1.1')
                subprocess.run(['git', '-C', str(root), 'commit', '--allow-empty', '-qm', 'Patch'], check=True)
                self.assertEqual(build_version.build_version(), '1.1.2')
                metadata.write_text(json.dumps({'version': '1.2.0'}))
                self.assertEqual(build_version.build_version(), '1.2.2')
            shallow = root / 'shallow'
            subprocess.run(['git', 'clone', '-q', '--depth=1', root.as_uri(), str(shallow)], check=True)
            with patch.object(build_version, 'ROOT', shallow), self.assertRaisesRegex(RuntimeError, 'full Git history'):
                build_version.build_version()

    def test_publication_validates_real_jar_and_uploads_before_leaving_draft(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            jar = root / 'versions/1.21.11/build/libs/skyblock-toolkit-1.1.44+mc1.21.11.jar'
            jar.parent.mkdir(parents=True)
            with zipfile.ZipFile(jar, 'w') as archive:
                archive.writestr('fabric.mod.json', json.dumps({'id': 'skyblocktoolkit', 'version': '1.1.44', 'depends': {'minecraft': '~1.21.11'}}))
            calls = []
            def run(args, **kwargs):
                calls.append(args)
                return subprocess.CompletedProcess(args, 1 if args[1:3] == ['release', 'view'] else 0)
            with patch.object(publish_patch, '__file__', str(root / 'scripts/publish_patch.py')), \
                    patch.object(publish_patch, 'build_version', return_value='1.1.44'), \
                    patch.object(publish_patch.subprocess, 'check_output', return_value='abc123\n'), \
                    patch.object(publish_patch.subprocess, 'run', side_effect=run):
                publish_patch.publish('1.21.11')
            self.assertEqual([c[2] for c in calls], ['view', 'create', 'upload', 'edit'])
            self.assertIn('--draft', calls[1])
            self.assertIn('--draft=false', calls[-1])
            self.assertIn('--latest=false', calls[-1])
            self.assertIn('v1.1.44-mc1.21.11', calls[-1])
            uploaded_complexify = Path(calls[2][4])
            uploaded_legacy = Path(calls[2][5])
            self.assertEqual(uploaded_complexify.name, 'complexify-1.1.44+mc1.21.11.jar')
            self.assertEqual(uploaded_legacy.name, jar.name)
            self.assertEqual(uploaded_complexify.read_bytes(), jar.read_bytes())
            self.assertEqual(uploaded_legacy.read_bytes(), jar.read_bytes())
            lunar_pack = Path(calls[2][6])
            self.assertEqual(lunar_pack.name, 'Complexify-Lunar-1.21.11.mrpack')
            with zipfile.ZipFile(lunar_pack) as archive:
                jar_path = 'overrides/mods/' + jar.name
                self.assertEqual(set(archive.namelist()), {'modrinth.index.json', jar_path})
                self.assertEqual(archive.read(jar_path), jar.read_bytes())
                index = json.loads(archive.read('modrinth.index.json'))
            self.assertEqual(index['versionId'], '1.1.44+mc1.21.11')
            self.assertEqual(index['dependencies'], {'minecraft': '1.21.11', 'fabric-loader': '0.18.4'})
            self.assertEqual([entry['path'] for entry in index['files']], ['mods/fabric-api-0.141.6+1.21.11.jar'])
            checksum = Path(calls[2][7]).read_text()
            self.assertEqual(checksum, ''.join(
                f'{hashlib.sha256(asset.read_bytes()).hexdigest()}  {asset.name}\n'
                for asset in (uploaded_complexify, uploaded_legacy, lunar_pack)
            ))


if __name__ == '__main__':
    unittest.main()
