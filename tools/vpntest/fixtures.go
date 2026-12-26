// Test-only signer; accepts no production signing key. Test assets are never linked into the APK.
package main

import (
	"archive/zip"
	"bytes"
	"crypto/ed25519"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"io"
	"os"
	"path/filepath"
	"strings"
)

func check(err error) {
	if err != nil {
		panic(err)
	}
}
func main() {
	pub, key, err := ed25519.GenerateKey(rand.Reader)
	check(err)
	dir := "build/vpn-test-assets"
	check(os.MkdirAll(dir, 0700))
	check(os.WriteFile("build/vpn-test.pub", []byte(base64.StdEncoding.EncodeToString(pub)), 0600))
	for _, id := range []string{"n2n-1", "tailcat-1", "n2n-2", "n2n-missing"} {
		input := strings.Replace(strings.Replace(id, "-missing", "-1", 1), "-2", "-1", 1)
		b, e := os.ReadFile("build/plugins/" + input + ".mvpn")
		check(e)
		r, e := zip.NewReader(bytes.NewReader(b), int64(len(b)))
		check(e)
		var m map[string]any
		var out bytes.Buffer
		z := zip.NewWriter(&out)
		for _, f := range r.File {
			src, e := f.Open()
			check(e)
			dst, e := z.Create(f.Name)
			check(e)
			if f.Name == "manifest.json" {
				check(json.NewDecoder(src).Decode(&m))
				if id == "n2n-missing" {
					m["version"] = 3
					m["entryClass"] = "xyz.liusui.maser.plugins.n2n.MissingEntry"
				} else if id == "n2n-2" {
					m["version"] = 2
				}
				check(json.NewEncoder(dst).Encode(m))
			} else {
				_, e := io.Copy(dst, src)
				check(e)
			}
			check(src.Close())
		}
		check(z.Close())
		if id == "n2n-2" || id == "n2n-missing" {
			b = out.Bytes()
		}
		hash := sha256.Sum256(b)
		digest := hex.EncodeToString(hash[:])
		delete(m, "files")
		delete(m, "entryClass")
		m["sha256"] = digest
		m["size"] = len(b)
		m["downloadUrl"] = "/api/v1/vpn/download/" + digest
		m["signatureB64"] = base64.StdEncoding.EncodeToString(ed25519.Sign(key, []byte("maser-vpn-v1:"+digest)))
		metadata, e := json.Marshal(m)
		check(e)
		check(os.WriteFile(filepath.Join(dir, id+".mvpn"), b, 0600))
		check(os.WriteFile(filepath.Join(dir, id+".json"), metadata, 0600))
	}
}
