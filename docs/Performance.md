# Performance

What we changed to make the app faster, newest first. Look here before you undo something that seems
odd, and add a line when you make something faster. The rules that came out of it are in
[The sky](The-sky.md#keeping-it-fast).

| Version | What changed | Why |
|---|---|---|
| 1.5.0 | Our own map gestures instead of a library | Less code, and only one thing decides when the map redraws |
| 1.4.3 | The forecast shows before air quality, warnings and the location arrive | The slowest one used to hold up everything |
| 1.4.2 | One downloader for all map tiles, most important first | Each radar frame had its own, with its own memory |
| 1.4.2 | Map tiles without rain take no memory | Most of them are empty |
| 1.2.6 | The number of raindrops and flakes has a limit | Heavy rain slowed down older phones |
| 1.2.5 | Clouds are two wide pictures that move | Many separate clouds took many more drawing steps |
| 1.2.4 | The real sky stands still while the moon's sky covers it | Two moving skies cost twice as much |
| 1.2.2 | The moon is made in three sizes and scaled | Every size in between was drawn from scratch while the page moved |
| 1.1.3 | The radar opens a little further out | A quarter of the tiles |
| 1.1.2 | The main page is a plain column with every card ready | Cards made while scrolling caused small stops |
| 1.1.1 | The grain over the sky is painted in once | It was drawn over the whole screen on every frame |
| 1.1.0 | The sky moves at the screen's own speed | A limit of 60 frames didn't fit 120 Hz screens and looked shaky |
| 1.1.0 | The fade under the status bar is a gradient on top | Fading the list itself needed a second copy of the screen |
| 1.0.9 | The first frame waits for the saved forecast and its sky, 0.8 seconds at most | You could see the app put itself together |
| 1.0.8 | The hourly chart works out its text and icons once | It measured about 70 labels on every redraw |
| 1.0.8 | Icons, the sun and glows are made once and reused | Making them on every frame caused stutters |
| 1.0.8 | The moon uses a smaller picture while it moves | Lighting a big moon on every frame was slow |
| 1.0.6 | The sky is painted at a third of the screen's size | It's soft anyway, and that's nine times less work |
| 1.0.6 | The frosted glass behind a card has a layer of its own | Scrolling redrew the text and charts too |
| 1.0.5 | Painted skies are kept | They were painted again each time something changed |
