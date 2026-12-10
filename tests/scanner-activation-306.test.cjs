const test=require('node:test'), assert=require('node:assert/strict'), fs=require('node:fs');
const src='app/src/main/java/it/carcode/scanner/';
const gate=fs.readFileSync(src+'LicenseGate.java','utf8');
test('portrait-safe hierarchy and readable activation fields',()=>{
  assert.match(gate,/new ScrollView/); 
  for(const copy of ['Nome del palmare','ID PALMARE','Copia ID','Codice di associazione','Incolla','Associa palmare'])
    assert.ok(gate.includes(copy),copy);
  assert.match(gate,/label\("v"\+version/);
  assert.match(gate,/label\(client\.device/);
  assert.match(gate,/otp\.setSaveEnabled\(false\)/);
});
test('standard local name preferences, not sent to the server',()=>{
  assert.match(gate,/LOCAL_PREFS="scanner_device_ui"/);
  assert.match(gate,/uiPrefs\.edit\(\)\.putString\("name",value\)/);
  assert.match(gate,/Copia ID/);
  assert.match(gate,/newPlainText\("ID palmare",client\.device\)/);
  assert.match(gate,/client\.call\("scanner_associa",version,code\)/);
});
test('no native modal and no automatic association or reset',()=>{
  assert.doesNotMatch(gate,/AlertDialog|Toast|DialogFragment/);
  assert.match(gate,/linkedPanel\.setVisibility\(associated\?View\.VISIBLE:View\.GONE\)/);
  assert.match(gate,/resetPanel\.setVisibility\(View\.GONE\)/);
  assert.match(gate,/if\(busy\|\|!client\.associated\(\)\|\|resetPanel\.getVisibility\(\)!=View\.VISIBLE\)return;\s*client\.clear\(\)/);
  assert.equal((gate.match(/run\(true,code\)/g)||[]).length,1);
  assert.equal((gate.match(/client\.clear\(\)/g)||[]).length,1);
  assert.match(gate,/setText\(code\);[\s\S]{1,120}Premi Associa palmare/);
});
test('existing identity, proof and separate realm storage retained',()=>{
  const existing=fs.readFileSync(src+'CompanyLicense.java','utf8');
  assert.match(existing,/getSharedPreferences\("company_license_v1"/);
  assert.match(existing,/KeyProperties\.KEY_ALGORITHM_AES/);
  assert.match(existing,/putString\("binding",value\)/);
  assert.match(existing,/d\.optString\("realm",LEGACY_REALM\)/);
  assert.match(fs.readFileSync('app/build.gradle','utf8'),/applicationId 'it\.carcode\.scanner'.*versionCode 24; versionName '3\.0\.6'/);
});
