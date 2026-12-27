// Puts the pack into the preview page: node textures/make-preview.js <output.html>. Run make-textures.js first.
const fs = require('fs'), path = require('path');
const pack = path.resolve(__dirname, '../src/main/resources/pack'), all = {};
for (const file of fs.readFileSync(path.join(pack, 'files.txt'), 'utf8').trim().split('\n')) {
  const data = fs.readFileSync(path.join(pack, file));
  all[file] = file.endsWith('.png') ? 'data:image/png;base64,' + data.toString('base64') : JSON.parse(data);
}
fs.writeFileSync(process.argv[2], fs.readFileSync(path.join(__dirname, 'preview/index.html'), 'utf8')
  .replace('/*PACK*/{}', () => JSON.stringify(all)));
