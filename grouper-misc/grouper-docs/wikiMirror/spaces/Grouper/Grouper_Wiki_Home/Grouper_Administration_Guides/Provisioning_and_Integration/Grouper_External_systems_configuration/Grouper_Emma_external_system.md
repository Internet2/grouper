---
title: "Grouper Emma external system"
space: Grouper
pageId: 443056180
version: 1
lastUpdated: 2026-12-13T21:28:26.736Z
url: https://grouper.atlassian.net/wiki/spaces/Grouper/pages/443056180/Grouper+Emma+external+system
---

> The Emma (e2ma) external system and provisioner are available in Grouper v7.11.0+, v6.8.0+, and v4.29.0+.

 

## Get the API keys and account id

 

1. Log in to Emma as an administrator
2. In the account settings, generate an API key
3. Copy the public key, the private key, and the account id

 The API docs are at [https://api.myemma.com/](https://api.myemma.com/)

 

## Configure the external system

 

| Setting | Value |
| --- | --- |
| External system type | Web service |
| Authentication type | Basic auth |
| Standard user/password order | true |
| User name | Emma public API key |
| Password | Emma private API key |
| URL | https://api.e2ma.net/ followed by the account id, e.g. https://api.e2ma.net/123456 (no trailing slash) |
| Test URL suffix | /groups |
| Test response body regex | ^\[.* |
| Delay after each call in ms | 350 (optional, see rate limit) |
| Page size | blank or up to 500 (Emma maximum, the default) |

 grouper-loader.properties

 
```
grouper.wsBearerToken.emmaProd.endpoint = https://api.e2ma.net/123456
grouper.wsBearerToken.emmaProd.httpAuthnType = basicAuth
grouper.wsBearerToken.emmaProd.basicAuthUser = <public API key>
grouper.wsBearerToken.emmaProd.basicAuthPassword = *******
grouper.wsBearerToken.emmaProd.basicAuthStandardUserOrder = true
grouper.wsBearerToken.emmaProd.testUrlSuffix = /groups
grouper.wsBearerToken.emmaProd.testUrlResponseBodyRegex = ^\[.*
grouper.wsBearerToken.emmaProd.delayAfterEachCallInMs = 350
```

 

## Rate limit

 Emma allows 180 calls per minute per account, and signals the limit with HTTP 403 "Rate Limit Exceeded" (not 429). Grouper retries a 403 or 429 with back-off (5 retries, sleeping 60 seconds plus 60 seconds more each time). A 403 from a real permission problem is also retried, so a bad key can take several minutes to fail. Set "Delay after each call in ms" to 350 to stay under the limit.

 

## Use the external system

 This external system is used by the [Grouper Emma provisioner](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/442499154/Grouper+Emma+provisioner).

 

## Grouper development team testing

 Set this in grouper.hibernate.properties (or set env var: GROUPER_MOCK_SERVICES=true)

 
```
grouper.is.mockServices = true
```

 URL for the mock service, the last path element is any numeric account id: /grouper/mockServices/emma/123456

 Set this in grouper.properties

 
```
grouperTest.exampleEmma.mockExternalSystem.configId = emmaDev

# optional: each new value makes the mock return one 403 Rate Limit Exceeded
grouperTest.exampleEmma.mock.throttleToken = 
```
