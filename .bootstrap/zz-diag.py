def edit(path, *pairs):
    text = open(path, encoding='utf-8').read()
    for start, end, new in pairs:
        i = text.index(start)
        j = text.index(end, i)
        text = text[:i] + new + text[j:]
    open(path, 'w', encoding='utf-8').write(text)

edit('backend/worker/src/firestore.js',
     ('    });\n    if (response.ok)', '    });\n    if (response.ok)', '      signal: AbortSignal.timeout(10_000),\n'),
     ('          const query = new URLSearchParams', '        set: (path, data)', '''          // The emulator never answers a plain GET that carries a transaction; batchGet works on both.
          const [{ found }] = await this.request(`${this.root}:batchGet`, {
            documents: [name(path)], transaction,
          });
          return found ? mapValues(found.fields ?? {}, decode) : null;
        },
'''))
edit('app/src/testProd/kotlin/id/nggr/familycontrol/ProdAppTest.kt',
     ('            setOf("android.permission.INTERNET"', '            info.requestedPermissions', '''            setOf(
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                // Added by Firebase Authentication to read Google Play services settings.
                "com.google.android.providers.gsf.permission.READ_GSERVICES",
            ),
'''))
edit('docs/REFERENCES.md',
     ('## Bundled assets', '## Bundled assets', '''## Server facts used

- [Firestore REST](https://firebase.google.com/docs/firestore/reference/rest): transactions, `batchGet` and preconditions.
- [Custom tokens](https://firebase.google.com/docs/auth/admin/create-custom-tokens): RS256, valid for at most one hour.
- [Cloudflare Workers limits](https://developers.cloudflare.com/workers/platform/limits/): free plan quotas.

'''))
