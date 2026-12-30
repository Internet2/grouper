---
title: "Grouper password and secret encryption (morphString)"
space: Grouper
pageId: 28549242
version: 25
lastUpdated: 2026-12-30T02:03:31.605Z
url: https://grouper.atlassian.net/wiki/spaces/Grouper/pages/28549242/Grouper+password+and+secret+encryption+morphString
---

You should externalize and encrypt Grouper LDAP and database passwords, especially in production. Grouper ships a **morphString** utility that uses a system key to symmetrically encrypt and decrypt sensitive values, so passwords never have to appear in clear text in your config files (GSH, GShell, morphString, morph).

 The goals are:

 

1. A password does not show in clear text when someone looks at a config file. Treat encrypted values as sensitive anyway, and remove them before you email a file or attach it to a ticket.
2. Config files and war files can be stored in version control without containing passwords.
3. Only people with access to the production host need to know the password, not developers who build and hand off the war to deploy.
4. Someone who finds a config file also needs the encryption key to get the password. Keep the key apart from the config files and backups.

 > **Applies to:** all current supported releases. Numbered keys and the m2 format are v7.11.0+, see Numbered keys and the m2 format below. Upgrading does not turn them on: after the upgrade, follow Move to key 2.
> 
>  **Access required:** this is a server-side deployment task, not a Grouper application privilege. You need filesystem access to the Grouper install to set the encryption key in `morphString.properties`, edit the config files that hold the passwords, and restart Grouper.

 

 

## Set the encryption key

> This sets key 1, which uses the original format. Before v7.11.0 it is the only key. In v7.11.0+:
> 
> 
> 
> - **New installs:** skip `encrypt.key` and set key 2 instead, see Numbered keys and the m2 format.
> - **Existing installs:** keep `encrypt.key` and add key 2. Key 1 still decrypts the existing values until it retires, 60 days after key 2 starts. Then remove it.

 In `morphString.properties`, set `encrypt.key` to a random alphanumeric string (case sensitive), or to the absolute pathname of a file that contains that string, or use `encrypt.key.elConfig` for an expression-language scriptlet (for example to read the key from an environment variable or file). Keep the key off the deployed host’s shared config — anyone with the key can decrypt the passwords.

 If your passwords contain slashes and you are not externalizing them to files, set `encrypt.disableExternalFileLookup = true` so Grouper does not try to interpret the value as a file path.

 A typical `morphString.properties`:

 
```text
# A random alphanumeric string, or an absolute path to a file containing it
encrypt.key = /opt/grouper/conf/grouperEncryptKey.txt

# Set to true if your passwords contain slashes and you do NOT want
# values looked up as external files
encrypt.disableExternalFileLookup = false
```

 

## Encrypt a password with morphString

 Run the `Encrypt` utility from a directory that contains your `morphString.properties` (with the encryption key). Use the `grouperClient` jar that matches your Grouper version; the morphString classes ship inside it. You can download it from Maven Central if you don’t already have it on the host:

 
```bash
# optional: download the grouperClient jar for your version
wget https://repo1.maven.org/maven2/edu/internet2/middleware/grouper/grouperClient/<version>/grouperClient-<version>.jar

# put morphString.properties (with your encrypt.key) in this directory, then:
$ java -cp .:grouperClient-<version>.jar edu.internet2.middleware.morphString.Encrypt
Type the string to encrypt (note: pasting might echo it back):
The encrypted string is: qN28V6C3Qt7ffqI4lSf/iQ==
```

In v7.11.0+, once key 2 is configured the encrypted string looks like `m2:2:...`, see Numbered keys and the m2 format.

 The utility masks the typed input by default. If masking causes problems (it relies on JVM console behavior), pass `dontMask` to read the value as plain input instead. That also makes it easy to script:

 
```bash
java -cp .:grouperClient-<version>.jar edu.internet2.middleware.morphString.Encrypt dontMask <<< "somePass" \
  | sed -n '2p' | sed 's/The encrypted string is: //'
Ev3sDTJm0evgFaQsE69WHA==
```

 

## Reference the encrypted password in configuration

 Once you have an encrypted string, replace the clear-text password in `grouper.hibernate.properties`, `subject.properties`, or any other Grouper password property in one of three ways. Grouper attempts to decrypt the value at startup using the key from `morphString.properties`.

 

### Inline encrypted value

 Put the encrypted string directly as the property value:

 
```text
hibernate.connection.password = qN28V6C3Qt7ffqI4lSf/iQ==
```

 

### External file

 Write the encrypted string to a file and set the property value to that file’s **absolute** path. Grouper detects that the value is a file (it contains a directory delimiter), reads the file, and decrypts the contents. This keeps the encrypted password out of the config file entirely.

 
```bash
$ echo 'qN28V6C3Qt7ffqI4lSf/iQ==' > /opt/pass/myGrouper/db.pass

# in grouper.hibernate.properties:
hibernate.connection.password = /opt/pass/myGrouper/db.pass
```

 

### Expression language (.elConfig)

 Use the `.elConfig` form of the property with an expression-language scriptlet. This is the most explicit option and is the style used by the shipped defaults:

 
```text
hibernate.connection.password.elConfig = ${elUtils.readFileIntoStringUtf8('/opt/pass/myGrouper/db.pass')}
```

 > An absolute path is required for the external-file forms. Grouper uses the "/" directory delimiter to tell an external file reference apart from a literal password string. If your literal password contains slashes, set `encrypt.disableExternalFileLookup = true` so it is not mistaken for a file path.

 The same approach works for any password Grouper reads, including LDAP subject source and provisioner bind credentials — encrypt the value with morphString and reference it inline, by file path, or via `.elConfig`.

## Numbered keys and the m2 format (v7.11.0+)

Grouper encrypts with numbered keys. Key 1 is `encrypt.key` in `morphString.properties`, and reads and writes the original format. Keys 2 and higher write the m2 format: AES-256-GCM with a random nonce for every value, an authenticated header, and a key derived with PBKDF2. m2 values look like `m2:<keyNumber>:<base64>`.

Adding key 2 is how a Grouper install moves to m2. Until then, the configuration review shows an error.

### Move to key 2

This is a separate step after the upgrade. You choose when to start, but once key 2 starts you have 60 days to finish.

> Upgrade every server (UI, WS, daemon and GSH) to v7.11.0+ before adding key 2. A server on an older version cannot decrypt m2 values, so during a rolling upgrade add key 2 only after the last server is upgraded.
> 
> Also during a rolling upgrade, report and workflow files saved in the Grouper database by an upgraded server open only on upgraded servers.

1. Generate the key. It must be generated: a typed or patterned value is refused and Grouper does not start. Use any one of:
  
  
  
  - `openssl rand -base64 32`
  - `java -cp grouperClient-<version>.jar edu.internet2.middleware.morphString.Encrypt generateKey`
  - in GSH, `MorphStringGsh.newKeySettings()`. This prints both settings, with a start time one to two hours ahead.
2. Add both settings to `morphString.properties` on every server: UI, WS, daemon and GSH. Each server needs the same value.
  
  
  ```text
  encrypt.key.2 = <output of openssl rand -base64 32>
  encrypt.key.2.encryptStartTimestamp = 2027-01-15T05:00:00Z
  ```
  
  
  
  - The start timestamp is UTC, in exactly the format `yyyy-MM-ddTHH:mm:ssZ`, and at most 24 hours in the future. Key 2 decrypts as soon as it is configured, and starts encrypting at the start timestamp, so put it on every server before then.
  - `encrypt.key.2` can also be the absolute path of a file which holds the key.
  - In the container, use environment variables instead (see Container below).
3. Restart every server before the start timestamp. From then on, new values are written as m2 with key 2.
4. Key 1 retires 60 days after key 2 starts. After that it is not used, not even to decrypt. Before then:
  
  
  
  - The morphString re-encrypt daemon converts the values stored in the database.
  - Values only a config file can hold must be encrypted again by hand and pasted in, on every server: `hibernate.connection.password` in `grouper.hibernate.properties`, and `grouperPasswordConfigOverride_*_pass` in the same file. Use `MorphStringGsh.encrypt()` in GSH, which prompts without echoing, or the `Encrypt` utility above. Do the same for encrypted values in environment variables, or in files read by an `.elConfig` setting.  
    **Wait until key 2 has started.** The result must begin with `m2:2:`. If it does not, it was encrypted with key 1 and stops working when key 1 retires.
  
  Leave `encrypt.key` in `morphString.properties` until key 1 retires, then remove it from every server. If you remove it earlier, the configuration review reports an error that key 1 is not configured.

| Days after key 2 starts | What happens |
| --- | --- |
| 1 | Check that `OTHER_JOB_morphStringReencrypt` ended in SUCCESS, and that the configuration review lists no settings still encrypted with key 1. |
| 39 | The daemon starts moving values still on key 1 from other config files to database config. |
| 46 | Configuration review warnings about values still on key 1 become errors. |
| 60 | Key 1 retires. Remove `encrypt.key` from `morphString.properties` on every server. |

**Rollback:** servers older than v7.11.0 cannot read values encrypted with key 2. After key 2 starts, going back to an older version needs a database backup and config files from before it started.

> If `hibernate.connection.password` in `grouper.hibernate.properties` is encrypted with a key which is about to retire, encrypt it again on every server before then. A server which restarts after the key retires cannot connect to the database. This applies to every rotation, not only to key 1.

### Login passwords in grouper.hibernate.properties

`grouperPasswordConfigOverride_*_pass` settings in `grouper.hibernate.properties` start with `m2:` if encrypted, or `plain:` if plain text. In v7.11.0+:

- While key 1 is in use, a value without a prefix works as before.
- Once key 1 is retired or is not configured, a value without a prefix is refused and that user cannot log in. This includes new installs which only have key 2.
- If the value is in a file or an environment variable, the prefix goes there. The container adds `plain:` to `GROUPERSYSTEM_QUICKSTART_PASS` by itself, unless it names a file.

```text
grouperPasswordConfigOverride_WS_someUser_pass = plain:thePassword
```

### Rotate to a new key

Rotation is the same steps with the next key number (`encrypt.key.3` in `morphString.properties`, ...). The encrypting key is the highest numbered key whose start timestamp has passed. Every lower key retires 60 days after a newer key starts.

- `encrypt.rotateAfterDays` in `morphString.properties` (default 730) is a reminder on the configuration review and in the startup log. Nothing stops working. -1 turns it off.
- Never reuse a key number or a secret.
- To retire a key early, for example if it leaked, set `encrypt.key.N.retireTimestamp` in `morphString.properties` (key 1: `encrypt.key.retireTimestamp`). It cannot be later than the 60 days, and the newest key cannot be retired.
- If a key leaked and someone may also have the encrypted values (a database backup or config files), change the passwords themselves too. Encrypting them again does not protect a copy made earlier.

### The morphString re-encrypt daemon

`OTHER_JOB_morphStringReencrypt` runs daily (`otherJob.morphStringReencrypt.quartzCron` in `grouper-loader.properties` or database config) and only re-encrypts values once key 2 or higher encrypts. Converting report and workflow files (below) does not depend on key 2. Keep it scheduled: after a new key is added it is what moves values off the older key before that key retires. Once everything is on the encrypting key a run finds nothing to do.

- It re-encrypts stored values with the encrypting key: database config, `grouper_password`, OAuth client secrets, and report and workflow instance keys.
- It converts report and workflow files from before v7.11.0 kept in the Grouper database (`grouper_file`) to plain text, whether or not key 2 is configured. If `grouperFile.database.encrypt` in `grouper.properties` is true (default false), new files in the database are encrypted, and the older ones are converted to that instead. Files on the file system or in S3 are always encrypted.
- It writes nothing, and the job ends in error, if a key on the daemon server is a different secret than the other servers use.
- From 21 days before an older key retires, values in config files layered with database config are saved, re-encrypted, to database config. Only the value Grouper uses is saved, from the config files on the daemon server, and then every server uses it. If servers have different values for the same setting, encrypt them again by hand before then.
- Values are never logged. The job ends in error if a value cannot be converted.
- `otherJob.morphStringReencrypt.dryRun = true` in `grouper-loader.properties` or database config only counts and reports.

### Container

Use these environment variables instead of `morphString.properties`. A setting in `morphString.properties` wins over the environment variable.

| Environment variable | Description |
| --- | --- |
| `GROUPER_MORPHSTRING_ENCRYPT_KEY_2` | Key 2 (`openssl rand -base64 32`) |
| `GROUPER_MORPHSTRING_ENCRYPT_KEY_2_FILE` | Instead of the above: a file which holds key 2 |
| `GROUPER_MORPHSTRING_ENCRYPT_KEY_2_ENCRYPT_START_TIMESTAMP` | UTC, e.g. 2027-01-15T05:00:00Z |
| `GROUPER_MORPHSTRING_ENCRYPT_KEY_2_RETIRE_TIMESTAMP` | Optional, retire key 2 early |
| `GROUPER_MORPHSTRING_ENCRYPT_KEY_RETIRE_TIMESTAMP` | Optional, retire key 1 early |

Use 3, 4, ... for later keys. A `quickstart` container which sets no key 2 generates one the first time it starts, and keeps it in the container.

### Backups and restores

- Keep each key’s settings, stored safely and apart from the database backups, for as long as it is configured.
- A restored database needs the keys which encrypted its values. A value encrypted with a key which has since retired cannot be decrypted, and must be entered again.
- Each server writes one `morphString.keyCheck.N` row per key, in `grouper.properties` in database config. These rows catch a server with a different secret for a key number, or one missing a key the others use. Delete a row only to start the check for that key over; it is written again at the next startup. If you removed `encrypt.key` from every server before it retired, and the re-encrypt daemon had already ended in SUCCESS, delete the `morphString.keyCheck.1` row to clear the error.

### Configuration review and startup log messages

| Severity | Message | What to do |
| --- | --- | --- |
| ERROR | The keys do not load | Grouper does not start. Fix the setting the message names. |
| ERROR | Key 1 is the only key | Add key 2 (above). |
| ERROR | No key encrypts yet | A new install whose first key starts later. Wait, or move the start earlier. |
| ERROR / WARNING | Key 1 is an example value / short, while it is in use | Add key 2. Key 1 retires 60 days after key 2 starts. |
| WARNING | The encrypting key is older than `encrypt.rotateAfterDays` in `morphString.properties` | Rotate to a new key. |
| WARNING | A retired key is still configured | Remove its settings. |
| WARNING (ERROR in the last 14 days) | Settings still encrypted with a key which retires soon | Let the daemon run, or encrypt again by hand the config file values it names. |
| WARNING (ERROR in the last 14 days, and after) | Password settings in `grouper.hibernate.properties` start with neither `m2:` nor `plain:` | Encrypt them, or put `plain:` in front. |
| ERROR | Settings encrypted with a retired or unknown key | Enter the value again. |
| ERROR | This server’s secret for a key number differs from other servers, or a key in use is missing | Give every server the same key settings. |
| WARNING | A key’s start timestamp is later here than first recorded | Use the same start timestamp on every server. |
| WARNING | A password setting is in both a config file and database config | The database value is used; remove the other one. |
