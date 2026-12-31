package com.todo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class PlaceSearchTest {
    @Test fun firstSearchAsksOnceAndSettingsGrantActivatesNearbyWithoutSavedSwitch() {
        val fresh = NearbyPermission(granted = false)
        assertTrue(fresh.shouldRequest)
        val denied = fresh.copy(asked = true)
        assertFalse(denied.shouldRequest)
        assertFalse(denied.enabled)
        assertTrue(denied.copy(granted = true).enabled)
        assertTrue(NearbyPermission(granted = true).enabled)
        assertFalse(NearbyPermission(granted = true).shouldRequest)
    }

    @Test fun explicitlyDisablingNearbySurvivesPermissionChanges() {
        val off = NearbyPermission(granted = false, preferred = false)
        assertFalse(off.shouldRequest)
        assertFalse(off.copy(granted = true).enabled)
    }

    @Test fun mixedSchoolQueryUsesAreaAndCategory() {
        assertEquals("兰州", schoolArea("兰州high school"))
        assertEquals("兰州", schoolArea("兰州 HIGH SCHOOL"))
        assertEquals("兰州", schoolArea("兰州中学"))
        assertNull(schoolArea("High School"))
        assertNull(schoolArea("High School Road"))
        assertNull(schoolArea("兰州西站"))
    }

    @Test fun geoJsonHandlesLongitudeFirstAndRetainsDistrict() {
        val places = parsePhotonPlaces("""
            {"features":[
                {"geometry":{"type":"Point","coordinates":[103.81,36.08]},
                 "properties":{"name":"学校","city":"兰州市","county":"城关区","street":"九洲中路","housenumber":"5"}},
                {"geometry":{"type":"Point","coordinates":[105,95]},"properties":{"name":"Invalid"}},
                {"geometry":{"type":"Point","coordinates":[]},"properties":{"name":"Missing"}},
                {"geometry":{"type":"Point","coordinates":[103,36]},"properties":{"street":"Street","housenumber":"10"}}
            ]}
        """.trimIndent())
        assertEquals(
            listOf(PlaceCandidate("学校", "九洲中路 5, 城关区, 兰州市", 36.08, 103.81),
                PlaceCandidate("Street 10", "", 36.0, 103.0)),
            placeChoices(emptyList(), places),
        )
    }

    @Test fun duplicatePlacesCollapseButSameNameAtDifferentAddressesRemains() {
        val downtown = PlaceCandidate("School", "Downtown", 36.07, 103.9)
        val east = downtown.copy(address = "East", longitude = 104.0)
        val duplicate = downtown.copy(latitude = 36.07001)
        assertEquals(listOf(downtown, east), placeChoices(listOf(duplicate, east), listOf(downtown)))
        val choices = placeChoices(listOf(east), List(20) { downtown.copy(name = "School $it") })
        assertEquals(21, choices.size)
        assertEquals(east, choices[5])
    }

    @Test fun fullSchoolNamesStayIntactAndBiasOnlyUsesRoundedCoordinates() {
        val name = "Centennial High School"
        assertNull(schoolArea(name))
        val plain = photonSearchUrl(name, null)
        assertTrue(plain.contains("q=Centennial+High+School&"))
        assertFalse(plain.contains("osm_tag"))
        assertFalse(plain.contains("lat="))
        val biased = photonSearchUrl(name, SearchOrigin(39.2834, -76.8234))
        assertTrue(biased.contains("&lat=39.3&lon=-76.8&"))
        assertFalse(biased.contains("bbox"))
    }

    @Test fun nearbySchoolOutOfFirstPageIsRankedBeforeDistantNamesakesAndNearbyFields() {
        val school = PlaceCandidate("Centennial High School", "Ellicott City, MD", 39.2536, -76.87)
        val distant = List(11) { school.copy(address = "Other $it", latitude = 33.0 + it / 20.0, longitude = -97.0) }
        val pool = distant + school + school.copy(name = "Centennial High School Field", latitude = 39.26)
        val unranked = placeChoices(emptyList(), pool, school.name)
        assertEquals(11, unranked.indexOf(school))
        assertTrue(school in unranked.take(exactNameCount(unranked, school.name.lowercase())))
        assertEquals(12, exactNameCount(unranked, school.name))
        val ranked = placeChoices(emptyList(), pool, school.name, SearchOrigin(39.26, -76.87))
        assertEquals(school, ranked.first())
        assertEquals(unranked.size, ranked.size)
        assertEquals(0.71, SearchOrigin(39.26, -76.87).distanceKm(school), 0.01)
    }

    @Test fun explicitCityTakesPrecedenceAndCampusDuplicatesCollapse() {
        val name = "Centennial High School"
        val places = parsePhotonPlaces("""
            {"features":[
                {"geometry":{"type":"Point","coordinates":[-76.8702,39.2536]},
                "properties":{"name":"$name","city":"Ellicott City","state":"Maryland","countrycode":"US",
                "street":"Centennial Lane","housenumber":"4300","postcode":"21042"}},
                {"geometry":{"type":"Point","coordinates":[-76.8687,39.2526]},
                "properties":{"name":"$name","city":"Ellicott City","state":"MD","countrycode":"US",
                "street":"Centennial Lane","housenumber":"4300","postcode":"21042"}}
            ]}
        """.trimIndent())
        val other = PlaceCandidate(name, "Frisco, TX", 33.1, -96.78)
        val ranked = placeChoices(listOf(other), places, "$name, Ellicott City", SearchOrigin(33.1, -96.8))
        assertEquals(2, ranked.size)
        assertEquals("4300 Centennial Lane, Ellicott City, Maryland, 21042", ranked.first().address)
    }

    @Test fun chosenCoordinatesSurviveSavingAndChangingTriggerButNotChangingAddress() {
        val place = PlaceCandidate("School", "East", 36.07, 104.0)
        val draft = NewReminderDraft(title = "Visit", locationTrigger = LocationTriggerType.Leaving)
            .withCustomPlace(place)
        val saved = draft.toReminder()
        assertEquals("School", saved.locationName)
        assertEquals(ReminderLocationPreset.Custom, saved.locationPreset)
        assertEquals(LocationTriggerType.Leaving, saved.locationTrigger)
        assertEquals(place.latitude, saved.locationLatitude!!, 0.0)
        val reopened = NewReminderDraft.fromReminder(saved, "list")
        assertEquals(place.longitude,
            reopened.copy(locationTrigger = LocationTriggerType.Arriving).toReminder().locationLongitude!!, 0.0)
        assertNull(reopened.copy(locationName = "Other School").toReminder().locationLatitude)
        assertNull(reopened.copy(locationPreset = ReminderLocationPreset.Home).toReminder().locationLongitude)
    }
}
