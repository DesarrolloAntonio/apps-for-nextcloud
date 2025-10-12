package com.desarrollodroide.nextcloudapps.network.serialization

object TestData {
    
    val BOARD_COMPLETE = """
        {
          "id": 1,
          "title": "Personal",
          "owner": {
            "primaryKey": "Marta",
            "uid": "Marta",
            "displayname": "Marta",
            "type": 0
          },
          "color": "0087C5",
          "archived": false,
          "labels": [
            {
              "id": 1,
              "title": "Finalizado",
              "color": "31CC7C",
              "boardId": 1,
              "cardId": null
            },
            {
              "id": 2,
              "title": "Para revisar",
              "color": "317CCC",
              "boardId": 1,
              "cardId": null
            }
          ],
          "acl": [
            {
              "id": 4,
              "participant": {
                "primaryKey": "User1",
                "uid": "User1",
                "displayname": "user1",
                "type": 0
              },
              "type": 0,
              "boardId": 1,
              "permissionEdit": false,
              "permissionShare": false,
              "permissionManage": false,
              "owner": false
            },
            {
              "id": 2,
              "participant": {
                "primaryKey": "admin",
                "uid": "admin",
                "displayname": "admin",
                "type": 1
              },
              "type": 1,
              "boardId": 1,
              "permissionEdit": true,
              "permissionShare": false,
              "permissionManage": false,
              "owner": false
            }
          ],
          "permissions": {
            "PERMISSION_READ": true,
            "PERMISSION_EDIT": true,
            "PERMISSION_MANAGE": true,
            "PERMISSION_SHARE": true
          },
          "users": [
            {
              "primaryKey": "Marta",
              "uid": "Marta",
              "displayname": "Marta",
              "type": 0
            },
            {
              "primaryKey": "User1",
              "uid": "User1",
              "displayname": "user1",
              "type": 0
            }
          ],
          "shared": 0,
          "stacks": [
            {
              "id": 1,
              "title": "Por hacer",
              "boardId": 1,
              "deletedAt": 0,
              "lastModified": 1759474597,
              "order": 1,
              "ETag": "a1aa0d4ecb90664f30c16776c2822a61"
            },
            {
              "id": 2,
              "title": "Haciendo",
              "boardId": 1,
              "deletedAt": 0,
              "lastModified": 1759472955,
              "order": 1,
              "ETag": "bef8709ced36cb000abac14141c6af42"
            }
          ],
          "activeSessions": [],
          "deletedAt": 0,
          "lastModified": 1759491529,
          "settings": {
            "notify-due": "all",
            "calendar": true
          },
          "ETag": "f8cb613ff52a23c9fa800845e9af9a8a"
        }
    """.trimIndent()

    val BOARD_WITH_EMPTY_SETTINGS = """
        {
          "id": 4,
          "title": "fffffff",
          "owner": {
            "primaryKey": "Marta",
            "uid": "Marta",
            "displayname": "Marta",
            "type": 0
          },
          "color": "e91e63",
          "archived": false,
          "labels": [],
          "acl": [],
          "permissions": {
            "PERMISSION_READ": true,
            "PERMISSION_EDIT": true,
            "PERMISSION_MANAGE": true,
            "PERMISSION_SHARE": true
          },
          "users": [
            {
              "primaryKey": "Marta",
              "uid": "Marta",
              "displayname": "Marta",
              "type": 0
            }
          ],
          "shared": 0,
          "stacks": [],
          "activeSessions": [],
          "deletedAt": 0,
          "lastModified": 1756130090,
          "settings": [],
          "ETag": "4732d3c5aa22c2fbcf889bc4494113bb"
        }
    """.trimIndent()

    val BOARD_MINIMAL = """
        {
          "id": 25,
          "title": "Test10BB",
          "owner": {
            "primaryKey": "Marta",
            "uid": "Marta",
            "displayname": "Marta",
            "type": 0
          },
          "color": "73bb0f",
          "archived": false,
          "labels": [],
          "acl": [],
          "permissions": {
            "PERMISSION_READ": true,
            "PERMISSION_EDIT": true,
            "PERMISSION_MANAGE": true,
            "PERMISSION_SHARE": true
          },
          "users": [
            {
              "primaryKey": "Marta",
              "uid": "Marta",
              "displayname": "Marta",
              "type": 0
            }
          ],
          "shared": 0,
          "stacks": [],
          "activeSessions": [],
          "deletedAt": 0,
          "lastModified": 1759482475,
          "settings": {
            "notify-due": "assigned",
            "calendar": true
          },
          "ETag": "14fc4546e5afece54371150d40fe48a9"
        }
    """.trimIndent()

    val BOARDS_LIST = """
        [
          {
            "id": 1,
            "title": "Personal",
            "owner": {
              "primaryKey": "Marta",
              "uid": "Marta",
              "displayname": "Marta",
              "type": 0
            },
            "color": "0087C5",
            "archived": false,
            "labels": [],
            "acl": [],
            "permissions": {
              "PERMISSION_READ": true,
              "PERMISSION_EDIT": true,
              "PERMISSION_MANAGE": true,
              "PERMISSION_SHARE": true
            },
            "users": [],
            "shared": 0,
            "stacks": [],
            "activeSessions": [],
            "deletedAt": 0,
            "lastModified": 1759491529,
            "settings": {
              "notify-due": "all",
              "calendar": true
            },
            "ETag": "f8cb613ff52a23c9fa800845e9af9a8a"
          },
          {
            "id": 4,
            "title": "fffffff",
            "owner": {
              "primaryKey": "Marta",
              "uid": "Marta",
              "displayname": "Marta",
              "type": 0
            },
            "color": "e91e63",
            "archived": false,
            "labels": [],
            "acl": [],
            "permissions": {
              "PERMISSION_READ": true,
              "PERMISSION_EDIT": true,
              "PERMISSION_MANAGE": true,
              "PERMISSION_SHARE": true
            },
            "users": [],
            "shared": 0,
            "stacks": [],
            "activeSessions": [],
            "deletedAt": 0,
            "lastModified": 1756130090,
            "settings": [],
            "ETag": "4732d3c5aa22c2fbcf889bc4494113bb"
          },
          {
            "id": 9,
            "title": "Otro1234567",
            "owner": {
              "primaryKey": "Marta",
              "uid": "Marta",
              "displayname": "Marta",
              "type": 0
            },
            "color": "ffa500",
            "archived": false,
            "labels": [],
            "acl": [],
            "permissions": {
              "PERMISSION_READ": true,
              "PERMISSION_EDIT": true,
              "PERMISSION_MANAGE": true,
              "PERMISSION_SHARE": true
            },
            "users": [],
            "shared": 0,
            "stacks": [
              {
                "id": 16,
                "title": "Lista1",
                "boardId": 9,
                "deletedAt": 0,
                "lastModified": 0,
                "order": 999,
                "ETag": "cfcd208495d565ef66e7dff9f98764da"
              }
            ],
            "activeSessions": [],
            "deletedAt": 0,
            "lastModified": 1758955101,
            "settings": {
              "notify-due": "assigned",
              "calendar": true
            },
            "ETag": "524f2156dd5d8c74ca1512e953075a0b"
          }
        ]
    """.trimIndent()
}
