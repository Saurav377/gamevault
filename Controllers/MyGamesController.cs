
using GameVault.Data;
using GameVault.Models;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;
using System.Text;
using System.Text.Json;

namespace GameVault.Controllers;

public class MyGamesController : Controller
{
    private readonly ApplicationDbContext _context;
    private static readonly JsonSerializerOptions ExportJsonOptions = new() { WriteIndented = true };

    public MyGamesController(ApplicationDbContext context)
    {
        _context = context;
    }



    public async Task<IActionResult> Index(string? search, string sortBy = "recent", string sortDirection = "desc")
    {
        IQueryable<MyGame> query = _context.MyGames
            .Include(m => m.Game);

        if (!string.IsNullOrWhiteSpace(search))
        {
            query = query.Where(m =>
                EF.Functions.Like(m.Game.Name, $"%{search}%"));
        }

        query = ApplySort(query, sortBy, sortDirection);

        var myGames = await query.ToListAsync();

        ViewBag.SortBy = sortBy;
        ViewBag.SortDirection = sortDirection;
        ViewBag.Search = search;

        return View(myGames);
    }

    [HttpGet]
    public async Task<IActionResult> Search(string? search, string sortBy = "recent", string sortDirection = "desc")
    {
        IQueryable<MyGame> query = _context.MyGames.Include(m => m.Game);

        if (!string.IsNullOrWhiteSpace(search))
            query = query.Where(m => EF.Functions.Like(m.Game.Name, $"%{search}%"));

        query = ApplySort(query, sortBy, sortDirection);
        var myGames = await query.ToListAsync();
        return PartialView("_MyGamesList", myGames);
    }

    [HttpGet]
    public async Task<IActionResult> Export()
    {
        var games = await _context.MyGames
            .AsNoTracking()
            .Include(m => m.Game)
            .OrderBy(m => m.Game.Name)
            .Select(m => new GameListExportItem
            {
                RawgId = m.Game.RawgId,
                Name = m.Game.Name,
                PosterUrl = m.Game.PosterUrl,
                ReleaseDate = m.Game.ReleaseDate,
                MetacriticScore = m.Game.MetacriticScore,
                PublicRating = m.Game.PublicRating,
                Genres = m.Game.Genres,
                Developer = m.Game.Developer,
                Publisher = m.Game.Publisher,
                MyRating = m.MyRating,
                CompletionPercentage = m.CompletionPercentage,
                Platform = m.Platform,
                DateCompleted = m.DateCompleted,
                PersonalNotes = m.PersonalNotes,
                DateAdded = m.DateAdded
            })
            .ToListAsync();

        var document = new GameListExportDocument
        {
            FormatVersion = 1,
            ExportedAtUtc = DateTime.UtcNow,
            Games = games
        };
        var text = "MYGAMELIST TEXT EXPORT\n" + JsonSerializer.Serialize(document, ExportJsonOptions);
        return File(Encoding.UTF8.GetBytes(text), "text/plain; charset=utf-8", $"my-games-{DateTime.UtcNow:yyyy-MM-dd}.txt");
    }

    [HttpPost]
    [ValidateAntiForgeryToken]
    [RequestSizeLimit(5_000_000)]
    public async Task<IActionResult> Import(IFormFile? file)
    {
        if (file is null || file.Length == 0)
        {
            TempData["ImportError"] = "Choose a non-empty GameVault text export to import.";
            return RedirectToAction("Index", "Settings");
        }

        if (file.Length > 5_000_000)
        {
            TempData["ImportError"] = "The text file is too large to import (5 MB maximum).";
            return RedirectToAction("Index", "Settings");
        }

        GameListExportDocument? document;
        try
        {
            using var reader = new StreamReader(file.OpenReadStream(), Encoding.UTF8, detectEncodingFromByteOrderMarks: true);
            var contents = await reader.ReadToEndAsync();
            const string header = "MYGAMELIST TEXT EXPORT\n";
            if (!contents.StartsWith(header, StringComparison.Ordinal))
                throw new InvalidDataException();

            document = JsonSerializer.Deserialize<GameListExportDocument>(contents[header.Length..]);
        }
        catch (Exception ex) when (ex is JsonException or InvalidDataException or DecoderFallbackException)
        {
            TempData["ImportError"] = "This file is not a valid MyGameList text export.";
            return RedirectToAction("Index", "Settings");
        }

        if (document is null || document.FormatVersion != 1 || document.Games is null || document.Games.Count > 10_000)
        {
            TempData["ImportError"] = "This export version or game list is not supported.";
            return RedirectToAction("Index", "Settings");
        }

        if (document.Games.Any(item => item.RawgId == 0 || string.IsNullOrWhiteSpace(item.Name) || item.Name.Length > 200 ||
                item.MyRating is < 0 or > 100 || item.CompletionPercentage is < 0 or > 100))
        {
            TempData["ImportError"] = "The export contains a game with invalid details. Nothing was imported.";
            return RedirectToAction("Index", "Settings");
        }

        var existingGames = await _context.Games.ToDictionaryAsync(game => game.RawgId);
        var alreadyInLibrary = await _context.MyGames
            .Select(myGame => myGame.Game.RawgId)
            .ToHashSetAsync();
        var seenInFile = new HashSet<int>();
        var added = 0;
        var skipped = 0;

        foreach (var item in document.Games)
        {
            if (!seenInFile.Add(item.RawgId) || alreadyInLibrary.Contains(item.RawgId))
            {
                skipped++;
                continue;
            }

            if (!existingGames.TryGetValue(item.RawgId, out var game))
            {
                game = new Game
                {
                    RawgId = item.RawgId,
                    Name = item.Name,
                    PosterUrl = item.PosterUrl,
                    ReleaseDate = item.ReleaseDate,
                    MetacriticScore = item.MetacriticScore,
                    PublicRating = item.PublicRating,
                    Genres = item.Genres,
                    Developer = item.Developer,
                    Publisher = item.Publisher,
                    Description = null
                };
                _context.Games.Add(game);
                existingGames.Add(item.RawgId, game);
            }

            _context.MyGames.Add(new MyGame
            {
                Game = game,
                MyRating = item.MyRating,
                CompletionPercentage = item.CompletionPercentage,
                Platform = item.Platform,
                DateCompleted = item.DateCompleted,
                PersonalNotes = item.PersonalNotes,
                DateAdded = item.DateAdded
            });
            alreadyInLibrary.Add(item.RawgId);
            added++;
        }

        await _context.SaveChangesAsync();
        TempData["Message"] = $"Imported {added} game{(added == 1 ? "" : "s")}. Skipped {skipped} already in your library or duplicated in the file.";
        return RedirectToAction("Index", "Settings");
    }

    private static IQueryable<MyGame> ApplySort(IQueryable<MyGame> query, string sortBy, string sortDirection)
    {
        var descending = sortDirection != "asc";
        query = sortBy switch
        {
            "name" => descending ? query.OrderByDescending(m => m.Game.Name) : query.OrderBy(m => m.Game.Name),
            "rating" => descending ? query.OrderByDescending(m => m.MyRating) : query.OrderBy(m => m.MyRating),
            "release" => descending ? query.OrderByDescending(m => m.Game.ReleaseDate) : query.OrderBy(m => m.Game.ReleaseDate),
            "completion" => descending ? query.OrderByDescending(m => m.DateCompleted) : query.OrderBy(m => m.DateCompleted),
            _ => descending ? query.OrderByDescending(m => m.DateAdded) : query.OrderBy(m => m.DateAdded)
        };
        return query;
    }

    private sealed class GameListExportDocument
    {
        public int FormatVersion { get; init; }
        public DateTime ExportedAtUtc { get; init; }
        public List<GameListExportItem>? Games { get; init; }
    }

    private sealed class GameListExportItem
    {
        public int RawgId { get; init; }
        public string Name { get; init; } = string.Empty;
        public string? PosterUrl { get; init; }
        public DateTime? ReleaseDate { get; init; }
        public int? MetacriticScore { get; init; }
        public double? PublicRating { get; init; }
        public string? Genres { get; init; }
        public string? Developer { get; init; }
        public string? Publisher { get; init; }
        public int? MyRating { get; init; }
        public int CompletionPercentage { get; init; }
        public string? Platform { get; init; }
        public DateTime? DateCompleted { get; init; }
        public string? PersonalNotes { get; init; }
        public DateTime DateAdded { get; init; }
    }




    public async Task<IActionResult> Details(int id)
    {
        var myGame = await _context.MyGames
            .Include(m => m.Game)
            .FirstOrDefaultAsync(m => m.Id == id);

        if (myGame == null)
        {
            return NotFound();
        }

        return View(myGame);
    }


    [HttpGet]
    public async Task<IActionResult> Edit(int id)
    {
        var myGame = await _context.MyGames
            .Include(m => m.Game)
            .FirstOrDefaultAsync(m => m.Id == id);

        if (myGame == null)
        {
            return NotFound();
        }

        return View(myGame);
    }


    [HttpPost]
    [ValidateAntiForgeryToken]
    public async Task<IActionResult> Edit(int id, MyGame updatedGame)
    {
        var myGame = await _context.MyGames
            .FirstOrDefaultAsync(m => m.Id == id);

        if (myGame == null)
        {
            return NotFound();
        }

        myGame.MyRating = updatedGame.MyRating;
        myGame.CompletionPercentage = updatedGame.CompletionPercentage;
        myGame.Platform = updatedGame.Platform;
        myGame.DateCompleted = updatedGame.DateCompleted;
        myGame.PersonalNotes = updatedGame.PersonalNotes;

        await _context.SaveChangesAsync();

        TempData["Message"] = "Game details updated successfully!";

        return RedirectToAction(nameof(Details), new { id });
    }


    [HttpPost]
    [ValidateAntiForgeryToken]
    public async Task<IActionResult> Remove(int id)
    {
        var myGame = await _context.MyGames
            .FirstOrDefaultAsync(m => m.Id == id);

        if (myGame == null)
        {
            return NotFound();
        }

        _context.MyGames.Remove(myGame);

        await _context.SaveChangesAsync();

        TempData["Message"] = "Game removed from MyGames.";

        return RedirectToAction(nameof(Index));
    }



}
