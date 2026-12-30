# Security

Found a hole, for example a way to make the installer or Umbra Studio run something it shouldn't? Please don't write it in a public issue. Use **Report a vulnerability** on the [Security page](../../security) of this repository.

Only the newest release gets fixes.

## Good to know

- `desktop/installer/certs/localtest.me.pem` contains a private key **on purpose**. It has been public in Sony-PMCA-RE for years, belongs to a name that only points to your own computer, and protects nothing. The camera needs it to talk to the installer over USB.
- The programs aren't signed. Compare their checksums with `SHA256SUMS.txt` in the release.
- Umbra Studio sends nothing anywhere. The installer only downloads the starter looks from this repository's release.
- The camera app is signed with Android's usual debug key, which everyone has. So only install it from here, or build it yourself.
