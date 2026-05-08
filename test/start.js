it.skip("Titolo del test", function () {
    const fileName = "TestFileName(29).txt";
    const filePath = `/home/saveriop/telecyclette/uploads/${fileName}`;
    const folders = filePath.split("/");
    const newFolders = folders.splice(
        folders.length - 1,
        1,
        "old-session-files",
        fileName
    );
    const newPath = folders.join("/");
    console.log("path", newPath);
    //fs.rename(filePath, newPath, (err) => console.log('Error', err))
});
it("move file", function () {
    const fileName = "TestFileName(29).txt";
    const filePath = `/home/saveriop/telecyclette/uploads/${fileName}`;
    const newPath = filePath.replace(
        `/${fileName}`,
        `/old-session-files/${fileName}`
    );
    console.log("new path", newPath);
});
