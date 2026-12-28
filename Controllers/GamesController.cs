
using GameVault.Services;
using GameVault.ViewModels;
using Microsoft.AspNetCore.Mvc;
using GameVault.Data;
using GameVault.Models;
using Microsoft.EntityFrameworkCore;

namespace GameVault.Controllers;

public class GamesController : Controller
{
    private readonly RawgService _rawgService;

    private readonly ApplicationDbContext _context;

    public GamesController(
        RawgService rawgService,
        ApplicationDbContext context)
    {
        _rawgService = rawgService;
        _context = context;
    }

    [HttpGet]
    public async Task<IActionResult> Search(string query)
    {
        if (string.IsNullOrWhiteSpace(query) || query.Trim().Length < 3)
        {
            ViewData["ModalPrefix"] = "search";
            ViewData["SearchQuery"] = query ?? "";

            return PartialView(
                "_GameSearchResults",
                new List<RawgGame>()
            );
        }

        var games = await _rawgService.SearchGamesAsync(query);

        ViewData["ModalPrefix"] = "search";
        ViewData["SearchQuery"] = query;

        return PartialView("_GameSearchResults", games);
    }


    [HttpGet]
    public async Task<IActionResult> SearchPage(string? query)
    {
        
        var viewModel = new GameSearchViewModel
        {
            Query = query ?? string.Empty
        };

        viewModel.TrendingGames =
            await _rawgService.GetTrendingGamesAsync();

        if (!string.IsNullOrWhiteSpace(query))
        {
            viewModel.Results =
                await _rawgService.SearchGamesAsync(query);
        }

        return View(viewModel);
    }


    [HttpPost]
    [ValidateAntiForgeryToken]
    public async Task<IActionResult> AddToMyGames(
        int rawgId,
        string? query,
        int? myRating,
        int? completionPercentage,
        string? platform,
        DateTime? dateCompleted,
        string? personalNotes)
    {
        // Check whether the game already exists
        var existingGame = await _context.Games
            .FirstOrDefaultAsync(g => g.RawgId == rawgId);

        if (existingGame != null)
        {
            var alreadyAdded = await _context.MyGames
                .AnyAsync(m => m.GameId == existingGame.Id);

            if (alreadyAdded)
            {
                TempData["Message"] = "This game is already in MyGames!";
                return RedirectToAction(nameof(SearchPage), new { query });
            }
        }

        // Fetch complete game information from RAWG
        var rawgGame = await _rawgService.GetGameDetailsAsync(rawgId);

        if (rawgGame == null)
        {
            TempData["Message"] = "Unable to retrieve game information.";
            return RedirectToAction(nameof(SearchPage), new { query });
        }

        // Create game metadata
        var game = existingGame ?? new Game
        {
            RawgId = rawgGame.Id,
            Name = rawgGame.Name,
            Description = rawgGame.Description,
            PosterUrl = rawgGame.BackgroundImage,
            ReleaseDate = DateTime.TryParse(
                rawgGame.Released, out var releaseDate)
                    ? releaseDate : null,
            MetacriticScore = rawgGame.Metacritic,
            PublicRating = rawgGame.Rating,
            Genres = string.Join(", ", rawgGame.Genres.Select(g => g.Name)),
            Developer = string.Join(", ", rawgGame.Developers.Select(d => d.Name)),
            Publisher = string.Join(", ", rawgGame.Publishers.Select(p => p.Name))
        };

        if (existingGame == null)
        {
            _context.Games.Add(game);
        }

        // Create your personal game record
        var myGame = new MyGame
        {
            Game = game,
            MyRating = myRating,
            CompletionPercentage = completionPercentage ?? 100,
            Platform = platform,
            DateCompleted = dateCompleted,
            PersonalNotes = personalNotes
        };

        _context.MyGames.Add(myGame);

        await _context.SaveChangesAsync();

        TempData["Message"] = $"{game.Name} added to MyGames!";

        return RedirectToAction(nameof(SearchPage), new { query });
    }


}
