package com.desarrollodroide.nextcloudapps.network.dav

/**
 * What a Nextcloud 35 answers to each DAV request, captured from a real one. Names and ids are made up.
 */
internal object DavSamples {
    /** Who the session belongs to, asked at the root. */
    val PRINCIPAL = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns" xmlns:oc="http://owncloud.org/ns" xmlns:nc="http://nextcloud.org/ns"><d:response><d:href>/remote.php/dav/</d:href><d:propstat><d:prop><d:current-user-principal><d:href>/remote.php/dav/principals/users/ana/</d:href></d:current-user-principal></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>"""

    /** The calendar home: a list shared read-only by somebody else among calendars and folders that are not task lists. */
    val LISTS = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns" xmlns:cal="urn:ietf:params:xml:ns:caldav" xmlns:cs="http://calendarserver.org/ns/" xmlns:oc="http://owncloud.org/ns" xmlns:nc="http://nextcloud.org/ns"><d:response><d:href>/remote.php/dav/calendars/luis/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype><d:current-user-privilege-set><d:privilege><d:write/></d:privilege><d:privilege><d:write-properties/></d:privilege><d:privilege><d:write-content/></d:privilege><d:privilege><d:unlock/></d:privilege><d:privilege><d:bind/></d:privilege><d:privilege><d:unbind/></d:privilege><d:privilege><d:write-acl/></d:privilege><d:privilege><d:read/></d:privilege><d:privilege><d:read-acl/></d:privilege><d:privilege><d:read-current-user-privilege-set/></d:privilege></d:current-user-privilege-set><d:owner><d:href>/remote.php/dav/principals/users/luis/</d:href></d:owner></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat><d:propstat><d:prop><d:displayname/><x1:calendar-color xmlns:x1="http://apple.com/ns/ical/"/><x1:calendar-order xmlns:x1="http://apple.com/ns/ical/"/><cal:supported-calendar-component-set/><d:sync-token/><oc:read-only/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat></d:response><d:response><d:href>/remote.php/dav/calendars/luis/personal/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/><cal:calendar/></d:resourcetype><d:displayname>Personal</d:displayname><x1:calendar-color xmlns:x1="http://apple.com/ns/ical/">#00679e</x1:calendar-color><x1:calendar-order xmlns:x1="http://apple.com/ns/ical/">0</x1:calendar-order><cal:supported-calendar-component-set><cal:comp name="VEVENT"/></cal:supported-calendar-component-set><d:current-user-privilege-set><d:privilege><d:write-acl/></d:privilege><d:privilege><d:write/></d:privilege><d:privilege><d:write-properties/></d:privilege><d:privilege><d:write-content/></d:privilege><d:privilege><d:unlock/></d:privilege><d:privilege><d:bind/></d:privilege><d:privilege><d:unbind/></d:privilege><d:privilege><d:read/></d:privilege><d:privilege><d:read-acl/></d:privilege><d:privilege><d:read-current-user-privilege-set/></d:privilege><d:privilege><cal:read-free-busy/></d:privilege></d:current-user-privilege-set><d:owner><d:href>/remote.php/dav/principals/users/luis/</d:href></d:owner><d:sync-token>http://sabre.io/ns/sync/2</d:sync-token></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat><d:propstat><d:prop><oc:read-only/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat></d:response><d:response><d:href>/remote.php/dav/calendars/luis/contact_birthdays/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/><cal:calendar/></d:resourcetype><d:displayname>Contact birthdays</d:displayname><x1:calendar-color xmlns:x1="http://apple.com/ns/ical/">#E9D859</x1:calendar-color><x1:calendar-order xmlns:x1="http://apple.com/ns/ical/">0</x1:calendar-order><cal:supported-calendar-component-set><cal:comp name="VEVENT"/></cal:supported-calendar-component-set><d:current-user-privilege-set><d:privilege><d:write-properties/></d:privilege><d:privilege><d:read/></d:privilege><d:privilege><d:read-acl/></d:privilege><d:privilege><d:read-current-user-privilege-set/></d:privilege><d:privilege><cal:read-free-busy/></d:privilege></d:current-user-privilege-set><d:owner><d:href>/remote.php/dav/principals/users/luis/</d:href></d:owner><d:sync-token>http://sabre.io/ns/sync/2</d:sync-token></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat><d:propstat><d:prop><oc:read-only/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat></d:response><d:response><d:href>/remote.php/dav/calendars/luis/trip_shared_by_ana/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/><cal:calendar/></d:resourcetype><d:displayname>trip (Ana)</d:displayname><x1:calendar-color xmlns:x1="http://apple.com/ns/ical/">#7A2F0C</x1:calendar-color><x1:calendar-order xmlns:x1="http://apple.com/ns/ical/">0</x1:calendar-order><cal:supported-calendar-component-set><cal:comp name="VTODO"/></cal:supported-calendar-component-set><d:current-user-privilege-set><d:privilege><d:write-properties/></d:privilege><d:privilege><d:read/></d:privilege><d:privilege><d:read-acl/></d:privilege><d:privilege><d:read-current-user-privilege-set/></d:privilege><d:privilege><cal:read-free-busy/></d:privilege></d:current-user-privilege-set><d:owner><d:href>/remote.php/dav/principals/users/ana/</d:href></d:owner><d:sync-token>http://sabre.io/ns/sync/3</d:sync-token><oc:read-only>1</oc:read-only></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response><d:response><d:href>/remote.php/dav/calendars/luis/inbox/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/><cal:schedule-inbox/></d:resourcetype><d:current-user-privilege-set><d:privilege><cal:schedule-deliver/></d:privilege><d:privilege><cal:schedule-deliver-invite/></d:privilege><d:privilege><cal:schedule-deliver-reply/></d:privilege><d:privilege><cal:schedule-query-freebusy/></d:privilege><d:privilege><d:unbind/></d:privilege><d:privilege><d:write-properties/></d:privilege><d:privilege><d:read/></d:privilege><d:privilege><d:read-acl/></d:privilege><d:privilege><d:read-current-user-privilege-set/></d:privilege></d:current-user-privilege-set><d:owner><d:href>/remote.php/dav/principals/users/luis/</d:href></d:owner></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat><d:propstat><d:prop><d:displayname/><x1:calendar-color xmlns:x1="http://apple.com/ns/ical/"/><x1:calendar-order xmlns:x1="http://apple.com/ns/ical/"/><cal:supported-calendar-component-set/><d:sync-token/><oc:read-only/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat></d:response></d:multistatus>"""

    /** What changed since a token. The content type tells tasks from events. */
    val CHANGES = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns" xmlns:cal="urn:ietf:params:xml:ns:caldav" xmlns:cs="http://calendarserver.org/ns/" xmlns:oc="http://owncloud.org/ns" xmlns:nc="http://nextcloud.org/ns">
 <d:response>
  <d:href>/remote.php/dav/calendars/ana/home/0f1e2d3c-0000-4000-8000-000000000001.ics</d:href>
  <d:propstat>
   <d:prop>
    <d:getetag>&quot;593e899dca45c4b99bbafc8dde5dd3e4&quot;</d:getetag>
    <d:getcontenttype>text/calendar; charset=utf-8; component=vtodo</d:getcontenttype>
   </d:prop>
   <d:status>HTTP/1.1 200 OK</d:status>
  </d:propstat>
 </d:response>
 <d:response>
  <d:href>/remote.php/dav/calendars/ana/home/no-stamp.ics</d:href>
  <d:propstat>
   <d:prop>
    <d:getetag>&quot;540d5700d76cffb505980e9ddd1475f5&quot;</d:getetag>
    <d:getcontenttype>text/calendar; charset=utf-8; component=vtodo</d:getcontenttype>
   </d:prop>
   <d:status>HTTP/1.1 200 OK</d:status>
  </d:propstat>
 </d:response>
 <d:sync-token>http://sabre.io/ns/sync/4</d:sync-token>
</d:multistatus>"""

    /** A token the server does not know because it is ahead of its own: no error, an older token. */
    val CHANGES_NONE = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns" xmlns:cal="urn:ietf:params:xml:ns:caldav" xmlns:cs="http://calendarserver.org/ns/" xmlns:oc="http://owncloud.org/ns" xmlns:nc="http://nextcloud.org/ns">
 <d:sync-token>http://sabre.io/ns/sync/4</d:sync-token>
</d:multistatus>"""

    /** A task deleted and created again at the same path since the token. It exists, and it is told as gone. */
    val CHANGES_DELETED_AND_BACK = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns" xmlns:cal="urn:ietf:params:xml:ns:caldav" xmlns:cs="http://calendarserver.org/ns/" xmlns:oc="http://owncloud.org/ns" xmlns:nc="http://nextcloud.org/ns">
 <d:response>
  <d:href>/remote.php/dav/calendars/ana/home/0f1e2d3c-0000-4000-8000-000000000001-deleted.ics</d:href>
  <d:status>HTTP/1.1 404 Not Found</d:status>
 </d:response>
 <d:response>
  <d:href>/remote.php/dav/calendars/ana/home/0f1e2d3c-0000-4000-8000-000000000001.ics</d:href>
  <d:status>HTTP/1.1 404 Not Found</d:status>
 </d:response>
 <d:sync-token>http://sabre.io/ns/sync/7</d:sync-token>
</d:multistatus>"""

    /** 403: a token that cannot be read. */
    val TOKEN_REFUSED = """<?xml version="1.0" encoding="utf-8"?>
<d:error xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns">
  <s:exception>Sabre\DAV\Exception\InvalidSyncToken</s:exception>
  <s:message>Invalid or unknown sync token</s:message>
  <d:valid-sync-token/>
</d:error>"""

    /** Two paths were asked for: the one that does not exist is left out, without a 404. */
    val MULTIGET = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns" xmlns:cal="urn:ietf:params:xml:ns:caldav" xmlns:cs="http://calendarserver.org/ns/" xmlns:oc="http://owncloud.org/ns" xmlns:nc="http://nextcloud.org/ns"><d:response><d:href>/remote.php/dav/calendars/ana/home/0f1e2d3c-0000-4000-8000-000000000001.ics</d:href><d:propstat><d:prop><d:getetag>&quot;593e899dca45c4b99bbafc8dde5dd3e4&quot;</d:getetag><cal:calendar-data>BEGIN:VCALENDAR
VERSION:2.0
PRODID:-//Sample//EN
BEGIN:VTODO
UID:0f1e2d3c-0000-4000-8000-000000000001
DTSTAMP:20261224T100000Z
SUMMARY:Buy milk
DUE;TZID=Europe/Berlin:20261228T170000
RRULE:FREQ=WEEKLY
X-OTHER-APP:kept
BEGIN:VALARM
ACTION:DISPLAY
DESCRIPTION:x
TRIGGER:-PT15M
END:VALARM
END:VTODO
END:VCALENDAR
</cal:calendar-data></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>"""

    /** 409: another file of the list has that `UID`. */
    val UID_TAKEN = """<?xml version="1.0" encoding="utf-8"?>
<d:error xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns">
  <s:exception>OCA\DAV\Exception\UidConflict</s:exception>
  <s:message>Calendar object with uid already exists in this calendar collection.</s:message>
  <cal:no-uid-conflict xmlns:cal="urn:ietf:params:xml:ns:caldav">
    <d:href xmlns:d="DAV:">/remote.php/dav/calendars/ana/home/0f1e2d3c-0000-4000-8000-000000000001.ics</d:href>
  </cal:no-uid-conflict>
</d:error>"""
}
