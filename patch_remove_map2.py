with open('/app/applet/app/src/main/java/com/example/ui/screens/HomeScreen.kt', 'r') as f:
    lines = f.readlines()

new_lines = []
skip = False
for i, line in enumerate(lines):
    if "var showMap by remember" in line:
        continue
    if "IconButton(onClick = { showMap = !showMap })" in line:
        skip = True
        continue
    if skip and "}" in line and "IconButton" not in lines[i-1] and "Icon(" not in lines[i-1] and "contentDescription =" not in lines[i-1] and "tint =" not in lines[i-1]:
        # wait, trying to skip line by line is risky. Let's do string replacement on the full text.
        pass

