The current folder contains a Java project built with Maven.
The part that interests me (the project proper) is in `icu4j/main`, and we publish 2 artifacts, `icu4j` (a shaded jar) and `icu4j-charset`.

I want to use proguard to strip out unused code. But I know there are problems there: reflection, SPI, data files, maybe more.
Analyze the project code and report on all the traps that would make proguard unreliable (what I mentioned above, and more if you find more).
Then propose a mechanism to mitigate those traps, so that one can run proguard unreliably.



