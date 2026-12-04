# Sun and map data

`app/src/main/assets/sun/` is built from these scripts; nothing is fetched by the app.

**places.tsv**: every place over 15,000 inhabitants (GeoNames, CC BY 4.0; credited in the app).
Download into one folder: `cities15000.zip` (unzipped), `admin1CodesASCII.txt`, `countryInfo.txt`
and `alternateNamesV2.zip` (unzipped `alternateNamesV2.txt`, for the German and local names) from
https://download.geonames.org/export/dump/, then `python3 build_places.py <folder> places.tsv`.

**land.bin**: country outlines for the world map, from Natural Earth 1:50m admin-0 countries
(public domain, `ne_50m_admin_0_countries.geojson` from github.com/nvkelso/natural-earth-vector):
`python3 build_land.py ne_50m_admin_0_countries.geojson land.bin 0.05`.

The plate codes' coordinates (`assets/lookup/plates.tsv`, two last columns) come from the GeoNames
country dumps (`<ISO>.zip` for the plate countries, unzipped into `<folder>/countries/`):
`python3 ../lookup/plate_coords.py <folder> plates.tsv`, run after `build_plates.py`; the codes with areas (Germany,
France, Austria, Switzerland, Italy, Spain, Poland) are then placed in them by `../lookup/plate_areas.py`.

**meteor_showers.tsv**: the Working List of Visual Meteor Showers (Table 5) of the International Meteor Organization's
2027 Meteor Shower Calendar, ed. J. Rendtel, IMO INFO(3-26), from https://www.imo.net/files/meteor-shower/cal2027.pdf (a new
edition comes out each summer: change the year in the URL). German names: de.wikipedia "Liste von Meteorströmen", revision
268111856 (CC BY-SA 4.0), from `https://de.wikipedia.org/w/api.php?action=parse&page=Liste_von_Meteorströmen&prop=wikitext|revid&format=json&formatversion=2`.
`pdftotext -layout cal2027.pdf cal2027.txt`, then `python3 build_showers.py cal2027.txt de_liste.json meteor_showers.tsv`.
Left out: the Antihelion Source, the two daytime showers and the Puppid-Velids (see the script). The table's dates hold for
2027 only, so the app works out each year's peak from the solar longitude; a test checks that against the calendar.
